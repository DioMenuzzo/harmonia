package com.hospital.harmonia.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Centralizes access configuration for the main database (harmonia).
 *
 * Uses HikariCP as a connection pool: avoids opening/closing a connection on
 * every operation (expensive) and avoids common "connection leak" bugs.
 *
 * MAIN DATABASE ACCESS -- host/port/name AND user/password are all resolved
 * together, in this priority order:
 *   1. DB_URL / DB_USER / DB_PASSWORD environment variables, if set on this
 *      workstation. A manual, per-machine override -- useful for
 *      troubleshooting a single station without touching the shared config
 *      below. Takes priority over everything else.
 *   2. db.host / db.port / db.name / db.user (/ db.password, if present) read
 *      from a small properties file on a hospital network share (see
 *      DEFAULT_SHARED_CONFIG_PATH / the HARMONIA_SHARED_CONFIG environment
 *      variable below). THIS IS THE NORMAL PRODUCTION PATH: when the
 *      database server moves (as happened going from the old "escocia"
 *      workstation to the "services" machine), only this ONE shared file
 *      needs to be edited -- no workstation needs to be reconfigured
 *      individually ever again.
 *   3. db.url / db.user / db.password in db.properties on the classpath
 *      (local development default, e.g. a developer's own machine with no
 *      access to the hospital share).
 *
 * AUTHENTICATION: production connects using SSPI (Windows/AD integrated
 * authentication) instead of a password -- every hospital workstation and
 * the "services" database server are domain-joined, so PostgreSQL validates
 * the caller's Windows/AD identity directly (pg_hba.conf uses the "sspi"
 * method, mapped via pg_ident.conf to a single, low-privilege application
 * role -- see the role name in db.user below). This means NO password needs
 * to live in the shared file, an environment variable, or anywhere else:
 * db.user in the shared file is just that PostgreSQL role's name (not a
 * secret), and db.password is simply absent/blank in production.
 * db.password still exists as a fallback for local development against a
 * PostgreSQL instance that isn't SSPI-enabled (e.g. a developer's own
 * machine running plain password auth) -- see db.properties.
 *
 * For SSPI to work, the pgjdbc driver needs the waffle-jna/jna libraries on
 * the classpath (see pom.xml); without them, pgjdbc simply can't respond to
 * the server's SSPI challenge and the connection fails.
 *
 * Reads configuration from src/main/resources/db.properties. In production,
 * prefer overriding these values with environment variables (DB_URL, DB_USER,
 * DB_PASSWORD) so credentials aren't committed to version control.
 */
public final class DatabaseConfig {

    private static final Logger log = LoggerFactory.getLogger(DatabaseConfig.class);

    private static final Properties PROPS = loadProperties();

    /**
     * Default location of the shared "where/how to reach the database right
     * now" file, on the hospital's network share. Overridable per machine via
     * the HARMONIA_SHARED_CONFIG environment variable, if this path ever
     * needs to be different on some workstation.
     *
     * A UNC path is used (rather than a mapped drive letter like Z:\) so it
     * resolves the same way regardless of how -- or whether -- each
     * individual workstation has the share mapped.
     */
    private static final String DEFAULT_SHARED_CONFIG_PATH =
            "\\\\10.10.70.10\\Softwares\\Claude\\db-location.properties";

    /** Lazily read at most once; null until the first access attempt. */
    private static Properties sharedConfigCache;
    private static boolean sharedConfigLoadAttempted = false;

    private DatabaseConfig() {
    }

    public static Connection getConnection() throws SQLException {
        return MainPoolHolder.DATA_SOURCE.getConnection();
    }

    // The JVM only loads (and only runs the static block of) a nested class the
    // first time one of its members is referenced -- that's what makes the
    // pool's initialization lazy (only happens on the first real getConnection() call).
    private static final class MainPoolHolder {
        static final HikariDataSource DATA_SOURCE = buildDataSource(
                resolveMainDbUrl(),
                resolveMainDbUser(),
                resolveMainDbPassword(),
                Integer.parseInt(PROPS.getProperty("db.pool.maxSize", "10")),
                Integer.parseInt(PROPS.getProperty("db.pool.minIdle", "2"))
        );
    }

    /** See the class-level javadoc for the full priority order and rationale. */
    private static String resolveMainDbUrl() {
        String envUrl = System.getenv("DB_URL");
        if (envUrl != null && !envUrl.isBlank()) {
            log.info("DB_URL definida via variável de ambiente nesta estação -- usando-a (tem prioridade sobre o arquivo compartilhado da rede).");
            return envUrl;
        }

        Properties shared = sharedConfig();
        String host = shared != null ? shared.getProperty("db.host") : null;
        String name = shared != null ? shared.getProperty("db.name") : null;
        if (host != null && !host.isBlank() && name != null && !name.isBlank()) {
            String port = shared.getProperty("db.port", "5432");
            log.info("Localização do banco obtida da pasta compartilhada.");
            return "jdbc:postgresql://" + host + ":" + port + "/" + name;
        }

        log.warn("Não foi possível obter a localização do banco pela pasta de rede compartilhada -- usando db.url do db.properties local (padrão de desenvolvimento).");
        return PROPS.getProperty("db.url");
    }

    /**
     * The PostgreSQL role to connect as. In production this is NOT a secret
     * -- it's just the name of the shared, low-privilege application role
     * (e.g. "harmonia_app") that every domain-authenticated connection maps
     * to via pg_ident.conf; the actual authentication happens through SSPI,
     * not this value.
     */
    private static String resolveMainDbUser() {
        String envUser = System.getenv("DB_USER");
        if (envUser != null && !envUser.isBlank()) {
            return envUser;
        }
        Properties shared = sharedConfig();
        String sharedUser = shared != null ? shared.getProperty("db.user") : null;
        if (sharedUser != null && !sharedUser.isBlank()) {
            return sharedUser;
        }
        return PROPS.getProperty("db.user");
    }

    /**
     * Only meaningful for non-SSPI setups (local development against a
     * plain password-auth PostgreSQL). In production this resolves to blank
     * and is simply ignored -- the server never asks for a password over
     * SSPI, so pgjdbc doesn't use it.
     */
    private static String resolveMainDbPassword() {
        String envPassword = System.getenv("DB_PASSWORD");
        if (envPassword != null && !envPassword.isBlank()) {
            return envPassword;
        }
        Properties shared = sharedConfig();
        String sharedPassword = shared != null ? shared.getProperty("db.password") : null;
        if (sharedPassword != null && !sharedPassword.isBlank()) {
            return sharedPassword;
        }
        return PROPS.getProperty("db.password");
    }

    /**
     * Reads the shared network config file once and caches the result
     * (including the "not available" outcome, so a missing/unreachable share
     * doesn't retry on every call). Returns null if the file is missing,
     * unreadable, or fails to parse -- callers always have a fallback.
     */
    private static synchronized Properties sharedConfig() {
        if (sharedConfigLoadAttempted) {
            return sharedConfigCache;
        }
        sharedConfigLoadAttempted = true;

        String sharedConfigPath = envOrDefault("HARMONIA_SHARED_CONFIG", DEFAULT_SHARED_CONFIG_PATH);
        Path path = Paths.get(sharedConfigPath);

        // NOTE: we used to pre-check with Files.isReadable(path) and log a
        // generic "not found or no permission" message on failure. That check
        // swallows the real underlying I/O exception, which made this
        // impossible to diagnose remotely -- during the SSPI rollout
        // (dez/2026) a hospital workstation could open this exact UNC path
        // fine from Explorer/Notepad, yet the JVM still reported "not
        // found/no permission" with no further detail (possibly antivirus/EDR
        // blocking java.exe's network access specifically, or some other
        // per-process restriction -- unconfirmed). Going straight to
        // Files.newInputStream and logging the real exception's type and
        // message gives a concrete reason (e.g. AccessDeniedException,
        // NoSuchFileException, "Logon failure...", etc.) to act on next time.
        Properties shared = new Properties();
        try (InputStream in = Files.newInputStream(path)) {
            shared.load(in);
        } catch (IOException e) {
            log.warn("Não foi possível ler o arquivo de configuração compartilhada ({}): {}: {}",
                    sharedConfigPath, e.getClass().getSimpleName(), e.getMessage());
            return null;
        } catch (RuntimeException e) {
            log.warn("Erro inesperado ao tentar ler o arquivo de configuração compartilhada ({}): {}: {}",
                    sharedConfigPath, e.getClass().getSimpleName(), e.getMessage());
            return null;
        }

        sharedConfigCache = shared;
        return shared;
    }

    private static HikariDataSource buildDataSource(String url, String user, String password,
                                                     int maxSize, int minIdle) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setUsername(user);
        config.setPassword(password);
        config.setMaximumPoolSize(maxSize);
        config.setMinimumIdle(minIdle);
        config.setConnectionTimeout(10_000);
        // IMPORTANT: by default Hikari tries to validate a connection AT THE
        // MOMENT the pool is created and kills the process
        // (PoolInitializationException) if it can't. Since
        // MainPoolHolder is initialized inside a static block (holder pattern
        // above), that exception becomes an ExceptionInInitializerError on the
        // first failure -- and after that, EVERY subsequent attempt to use the
        // class becomes a NoClassDefFoundError. Neither of those is an
        // Exception (they're Error), so they aren't caught by the catch
        // (Exception e) blocks spread across the controllers, and the whole
        // application stays broken until the program is restarted, with no
        // user-friendly alert on screen.
        // With initializationFailTimeout < 0, Hikari does NOT validate a
        // connection when the pool is created: the first real connection
        // attempt only happens (and can only fail) inside getConnection(), as
        // a normal SQLException -- which is what the DAOs/controllers already
        // know how to handle.
        config.setInitializationFailTimeout(-1);
        log.info("Connection pool created for {} (maxPoolSize={}, minIdle={})",
                maskCredentials(url), maxSize, minIdle);
        return new HikariDataSource(config);
    }

    /** Never log the raw JDBC URL as-is if it happens to carry credentials in the query string. */
    private static String maskCredentials(String url) {
        if (url == null) {
            return "null";
        }
        return url.replaceAll("(?i)(password|user)=[^&]*", "$1=***");
    }

    private static Properties loadProperties() {
        Properties props = new Properties();
        try (InputStream in = DatabaseConfig.class.getClassLoader().getResourceAsStream("db.properties")) {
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

    private static String envOrDefault(String envVar, String defaultValue) {
        String value = System.getenv(envVar);
        return (value != null && !value.isBlank()) ? value : defaultValue;
    }
}
