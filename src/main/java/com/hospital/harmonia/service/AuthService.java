package com.hospital.harmonia.service;

import com.hospital.harmonia.dao.UserDao;
import com.hospital.harmonia.dao.impl.UserDaoImpl;
import com.hospital.harmonia.model.AuditLogEntry;
import com.hospital.harmonia.model.User;
import com.hospital.harmonia.util.PasswordUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserDao userDao;
    private final AuditLogService auditLogService;

    public AuthService() {
        this(new UserDaoImpl(), new AuditLogService());
    }

    /** Package-visible constructor allowing a test double to be injected (see AuthServiceTest). */
    AuthService(UserDao userDao) {
        this(userDao, new AuditLogService());
    }

    AuthService(UserDao userDao, AuditLogService auditLogService) {
        this.userDao = userDao;
        this.auditLogService = auditLogService;
    }

    public Optional<User> authenticate(String username, String password) {
        Optional<User> user = userDao.findByUsername(username)
                .filter(u -> PasswordUtil.verify(password, u.getPasswordHash()));
        if (user.isPresent()) {
            log.info("Successful login: username={}", username);
            auditLogService.registrar(new AuditLogEntry(
                    String.valueOf(user.get().getId()), username, "LOGIN",
                    "usuarios", String.valueOf(user.get().getId()), null));
        } else {
            log.warn("Failed login attempt: username={}", username);
            auditLogService.registrar(new AuditLogEntry(
                    null, username, "LOGIN_FALHO",
                    "usuarios", null, null));
        }
        return user;
    }
}