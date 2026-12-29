package com.hospital.harmonia.model;

import java.time.LocalDateTime;

/**
 * A single audit-log event: who did what, to which entity, and when.
 * Persisted in MongoDB instead of Postgres because each kind of action
 * carries a different shape of detail (a login doesn't have the same
 * fields as a permission change), which is awkward to model as fixed SQL
 * columns.
 */
public class AuditLogEntry {

    private final String usuarioId;
    private final String usuarioNome;
    private final String acao;
    private final String entidade;
    private final String entidadeId;
    private final String detalhes;
    private final LocalDateTime timestamp;

    public AuditLogEntry(String usuarioId, String usuarioNome, String acao,
                          String entidade, String entidadeId, String detalhes) {
        this.usuarioId = usuarioId;
        this.usuarioNome = usuarioNome;
        this.acao = acao;
        this.entidade = entidade;
        this.entidadeId = entidadeId;
        this.detalhes = detalhes;
        this.timestamp = LocalDateTime.now();
    }

    public String getUsuarioId() { return usuarioId; }
    public String getUsuarioNome() { return usuarioNome; }
    public String getAcao() { return acao; }
    public String getEntidade() { return entidade; }
    public String getEntidadeId() { return entidadeId; }
    public String getDetalhes() { return detalhes; }
    public LocalDateTime getTimestamp() { return timestamp; }
}