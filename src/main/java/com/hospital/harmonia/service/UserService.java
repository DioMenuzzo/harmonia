package com.hospital.harmonia.service;

import com.hospital.harmonia.dao.UserDao;
import com.hospital.harmonia.dao.impl.UserDaoImpl;
import com.hospital.harmonia.model.AuditLogEntry;
import com.hospital.harmonia.model.Role;
import com.hospital.harmonia.model.User;
import com.hospital.harmonia.util.PasswordUtil;
import com.hospital.harmonia.util.SessionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private static final Path PHOTOS_FOLDER = Path.of("fotos_perfil");
    private final UserDao userDao;
    private final AuditLogService auditLogService;

    public UserService() {
        this(new UserDaoImpl(), new AuditLogService());
    }

    /** Package-visible constructor allowing a test double to be injected (see UserServiceTest). */
    UserService(UserDao userDao) {
        this(userDao, new AuditLogService());
    }

    UserService(UserDao userDao, AuditLogService auditLogService) {
        this.userDao = userDao;
        this.auditLogService = auditLogService;
    }

    /**
     * Copies the chosen photo into the local photos folder and updates the
     * user's record. CIAU-only (dez/2026): accounts in Harmonia belong to a
     * hospital sector, not an individual, so only the admin changes a
     * profile picture now, for whichever account they pick in Gerenciar
     * Usuários -- see UserManagementController.onChangePhoto. There used to
     * also be a self-service path (any logged-in user changing their own
     * photo from Preferências), removed together with this change.
     */
    public String updateProfilePicture(int userId, Path sourceFile) throws IOException {
        Files.createDirectories(PHOTOS_FOLDER);
        String newName = "usuario_" + userId + "_" + sourceFile.getFileName();
        Path destination = PHOTOS_FOLDER.resolve(newName);
        try {
            Files.copy(sourceFile, destination, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.error("Failed to save profile picture for userId={}", userId, e);
            throw e;
        }

        userDao.updateProfilePicture(userId, destination.toString());
        return destination.toString();
    }

    /** All registered users -- feeds the user management screen (CIAU only). */
    public List<User> findAll() {
        return userDao.findAll();
    }

    /**
     * Updates the username, display name and/or password of the given user.
     * Only touches whichever field was actually filled in (null/blank = keep
     * unchanged), so the CIAU admin can change just the username, just the
     * display name, just the password, or any combination at once from the
     * same form. The new password, if any, is hashed here before reaching
     * the database -- it's never stored in plain text.
     *
     * Every field is saved through userDao.updateCredentials as a single
     * atomic operation: with separate DAO calls (the old behavior), a
     * failure partway through could leave the account with some fields
     * updated and others not, reported to the admin as a single failed
     * "update credentials" action that actually half-succeeded.
     *
     * Logs a CREDENCIAIS_ALTERADAS audit entry (see registrarAcao) recording
     * which field(s) were changed, without ever storing the new values
     * themselves in the audit trail.
     *
     * @throws IllegalArgumentException if the new username is already taken by another account
     */
    public void updateCredentials(int userId, String newUsername, String newDisplayName, String newPlainPassword) {
        String trimmedUsername = (newUsername != null && !newUsername.isBlank()) ? newUsername.trim() : null;
        String trimmedDisplayName = (newDisplayName != null && !newDisplayName.isBlank()) ? newDisplayName.trim() : null;
        String newPasswordHash = (newPlainPassword != null && !newPlainPassword.isBlank())
                ? PasswordUtil.hash(newPlainPassword) : null;
        userDao.updateCredentials(userId, trimmedUsername, trimmedDisplayName, newPasswordHash);
        String detalhes = String.format("username_alterado=%s, nome_exibicao_alterado=%s, senha_alterada=%s",
                trimmedUsername != null, trimmedDisplayName != null, newPasswordHash != null);
        registrarAcao("CREDENCIAIS_ALTERADAS", userId, detalhes);
    }

    /**
     * Registers a new account (CIAU only, enforced by the screen -- see
     * UserManagementController.initialize). The password is hashed here
     * before reaching the database, same as updateCredentials.
     *
     * @throws IllegalArgumentException if a required field is missing or the username is already taken
     */
    public User register(String username, String displayName, String plainPassword, Role role,
                          boolean accessCafeteria, boolean accessAgendaTelefonica, boolean accessTechnicalSupport) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Nome de usuário é obrigatório.");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("Nome de exibição é obrigatório.");
        }
        if (plainPassword == null || plainPassword.isBlank()) {
            throw new IllegalArgumentException("Senha é obrigatória.");
        }
        if (role == null) {
            throw new IllegalArgumentException("Perfil é obrigatório.");
        }
        User user = new User();
        user.setUsername(username.trim());
        user.setDisplayName(displayName.trim());
        user.setPasswordHash(PasswordUtil.hash(plainPassword));
        user.setRole(role);
        user.setAccessCafeteria(accessCafeteria);
        user.setAccessAgendaTelefonica(accessAgendaTelefonica);
        user.setAccessTechnicalSupport(accessTechnicalSupport);
        return userDao.save(user);
    }

    public void deactivate(int userId) {
        userDao.deactivate(userId);
        registrarAcao("EXCLUSAO", userId, "Conta desativada (soft-delete).");
    }

    public void activate(int userId) {
        userDao.activate(userId);
        registrarAcao("REATIVACAO", userId, "Conta reativada.");
    }

    /**
     * Changes which Role (RH/FINANCEIRO/CIAU) the given account has (CIAU
     * only, enforced by the screen -- UserManagementController additionally
     * blocks the currently logged-in admin from changing their OWN role away
     * from CIAU, the same self-lockout guard used for deactivate()/the
     * screen's INATIVAR button). Does not touch that account's per-module
     * access flags -- see Role's class comment for why those are a separate
     * setting now, not role-derived.
     */
    public void updateRole(int userId, Role newRole) {
        userDao.updateRole(userId, newRole);
        registrarAcao("PERFIL_ALTERADO", userId, "novo_perfil=" + newRole);
    }

    /** Updates which modules the given account can open (CIAU only, enforced by the screen). */
    public void updateModuleAccess(int userId, boolean accessCafeteria, boolean accessAgendaTelefonica,
                                    boolean accessTechnicalSupport) {
        userDao.updatePermissions(userId, accessCafeteria, accessAgendaTelefonica, accessTechnicalSupport);
        String detalhes = String.format(
                "acesso_refeitorio=%s, acesso_agenda_telefonica=%s, acesso_assistencia_tecnica=%s",
                accessCafeteria, accessAgendaTelefonica, accessTechnicalSupport);
        registrarAcao("PERMISSAO_ALTERADA", userId, detalhes);
    }

    /**
     * Records who performed a sensitive user-management action (the
     * currently logged-in CIAU account, per SessionManager) and on which
     * target account. Centralized here so each call site above stays a
     * one-liner, and so a missing session (e.g. called outside a normal
     * login flow) degrades to "desconhecido" instead of throwing.
     */
    private void registrarAcao(String acao, int targetUserId, String detalhes) {
        User actor = SessionManager.getLoggedInUser();
        String actorId = actor != null ? String.valueOf(actor.getId()) : null;
        String actorName = actor != null ? actor.getUsername() : "desconhecido";
        auditLogService.registrar(new AuditLogEntry(
                actorId, actorName, acao, "usuarios", String.valueOf(targetUserId), detalhes));
    }
}