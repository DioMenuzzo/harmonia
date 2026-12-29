package com.hospital.harmonia.service;

import com.hospital.harmonia.config.MongoConfig;
import com.hospital.harmonia.model.AuditLogEntry;
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.format.DateTimeFormatter;

/**
 * Records audit events (who did what, when) to MongoDB. This is a
 * best-effort, secondary concern: a failure to write the audit log must
 * NEVER block or fail the user's original action (login, permission
 * change, deletion, ...), so every exception here is caught and logged
 * locally instead of propagated to the caller.
 */
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    public void registrar(AuditLogEntry entry) {
        try {
            MongoCollection<Document> collection = MongoConfig.getAuditLogCollection();
            Document doc = new Document()
                    .append("usuarioId", entry.getUsuarioId())
                    .append("usuarioNome", entry.getUsuarioNome())
                    .append("acao", entry.getAcao())
                    .append("entidade", entry.getEntidade())
                    .append("entidadeId", entry.getEntidadeId())
                    .append("detalhes", entry.getDetalhes())
                    .append("timestamp", entry.getTimestamp().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
            collection.insertOne(doc);
        } catch (Exception e) {
            log.error("Failed to write audit log entry (acao={}, entidade={})",
                    entry.getAcao(), entry.getEntidade(), e);
        }
    }
}