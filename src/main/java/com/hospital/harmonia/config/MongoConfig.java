package com.hospital.harmonia.config;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.concurrent.TimeUnit;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Centralizes access configuration for the MongoDB used by the audit log
 * (see AuditLogService). Mirrors DatabaseConfig's lazy-holder idiom, but
 * unlike HikariCP, the Mongo driver doesn't validate a connection at
 * creation time -- it only connects on the first real operation -- so a
 * misconfigured or unreachable Atlas cluster can't break anything else in
 * the application at startup.
 *
 * Reads configuration from src/main/resources/db.properties. In production,
 * prefer overriding mongo.uri with the MONGO_URI environment variable so the
 * real connection string (which carries the database password) is never
 * committed to version control.
 */
public final class MongoConfig {

    private static final Logger log = LoggerFactory.getLogger(MongoConfig.class);

    private static final Properties PROPS = loadProperties();

    private MongoConfig() {
    }

    public static MongoCollection<Document> getAuditLogCollection() {
        return ClientHolder.DATABASE.getCollection("audit_log");
    }

    private static final class ClientHolder {
        static final MongoClient CLIENT = MongoClients.create(
                MongoClientSettings.builder()
                        .applyConnectionString(new ConnectionString(
                                envOrProperty("MONGO_URI", PROPS, "mongo.uri")))
                        .applyToClusterSettings(builder ->
                                builder.serverSelectionTimeout(3, TimeUnit.SECONDS))
                        .build()
        );
        static final MongoDatabase DATABASE = CLIENT.getDatabase(
                envOrProperty("MONGO_DATABASE", PROPS, "mongo.database"));
    }
    
    private static Properties loadProperties() {
        Properties props = new Properties();
        try (InputStream in = MongoConfig.class.getClassLoader().getResourceAsStream("db.properties")) {
            if (in != null) {
                props.load(in);
            } else {
                log.warn("db.properties not found on the classpath -- relying entirely on environment variables.");
            }
        } catch (IOException e) {
            log.error("Failed to load db.properties", e);
            throw new RuntimeException("Não foi possível carregar db.properties", e);
        }
        return props;
    }

    private static String envOrProperty(String envVar, Properties props, String propKey) {
        String value = System.getenv(envVar);
        return (value != null && !value.isBlank()) ? value : props.getProperty(propKey);
    }
}