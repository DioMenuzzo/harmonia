package com.hospital.harmonia.model;

/**
 * System access roles.
 *
 * Module access (Refeitório/Agenda Telefônica/Assistência Técnica) USED TO be
 * fully determined by this enum (RH -> Refeitório, FINANCEIRO -> Agenda,
 * CIAU -> everything). It's now a per-user setting instead (see
 * User.isAccessCafeteria/isAccessAgendaTelefonica/isAccessTechnicalSupport,
 * editable per account on the Gerenciar Usuários screen), because a real
 * account doesn't always fit neatly into exactly one module -- someone might
 * need both Refeitório and Agenda, for instance. Role now only labels the
 * account (shown in the users table, e.g. for billing/organizational
 * purposes) and still gates the Gerenciar Usuários screen itself
 * (canManageUsers) -- that one stays role-based and ADMINISTRADOR-only,
 * deliberately NOT exposed as a per-user checkbox: it's the admin screen that
 * hands out every other permission, so letting it be self/other-granted
 * through the same checkbox list it controls would be a privilege-escalation
 * hole.
 *
 * dez/2026: simplified from 3 values (RH, FINANCEIRO, CIAU) down to these 2.
 * Once module access moved to the per-user checkboxes above, RH and
 * FINANCEIRO stopped meaning anything different from each other -- neither
 * one gated anything on its own anymore, they were just two labels for the
 * same "not an admin" account. CIAU (the only role that ever actually gated
 * something) was renamed to the more self-explanatory ADMINISTRADOR at the
 * same time. See db/migrations/2026-12-29_simplificar_perfis.sql for the
 * one-time data migration (RH/FINANCEIRO -> USUARIO, CIAU -> ADMINISTRADOR)
 * that has to run against any database created before this change.
 *
 * NOTE: the constant names (USUARIO, ADMINISTRADOR) intentionally match the
 * literal values stored in the "perfil" column (and its CHECK constraint) in
 * the database, which still uses the Portuguese names. Rename these together
 * with another database migration if that ever changes again.
 */
public enum Role {
    USUARIO,
    ADMINISTRADOR;

    public boolean canManageUsers() {
        // Current rule: only ADMINISTRADOR can change other accounts'
        // username/password/perfil or module permissions, and only
        // ADMINISTRADOR can reach this screen at all.
        return this == ADMINISTRADOR;
    }
}
