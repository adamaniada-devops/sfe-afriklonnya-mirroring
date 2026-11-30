package com.afriklonnya.sfe.dev.backend.setup;

import com.afriklonnya.sfe.dev.bootstrap.ApplicationBootstrap;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import java.util.Properties;

/**
 * Configuration de la base PostgreSQL et de Redis depuis l'interface.
 *
 * <p>Accès : en mode initial (setup), uniquement depuis la machine locale.
 * En mode normal, réservé au rôle ADMIN (règle déclarée dans SecurityConfig).</p>
 */
@Slf4j
@RestController
@RequestMapping("/v1/setup")
public class SetupController {

    private static final String JDBC_POSTGRES_PREFIX = "jdbc:postgresql://";
    private static final String DEFAULT_SERVER_PORT = "8099";
    private static final String DEFAULT_REDIS_TIMEOUT = "2000ms";
    private static final int CONNECTION_TIMEOUT_SECONDS = 5;

    @Value("${sfe.setup-mode:false}")
    private boolean setupMode;

    /** Indique au frontend si la configuration initiale est requise. */
    @GetMapping("/status")
    public SetupStatus status() {
        return new SetupStatus(setupMode);
    }

    @GetMapping("/database")
    public ResponseEntity<Object> getDatabaseSettings(HttpServletRequest request) {
        if (!isAllowed(request)) {
            return forbidden();
        }
        return ResponseEntity.ok(DatabaseSettingsView.from(DatabaseSettingsFile.load()));
    }

    /**
     * Valide, teste la connexion PostgreSQL, enregistre puis redémarre le contexte.
     * Le mot de passe laissé vide conserve la valeur déjà enregistrée.
     */
    @PutMapping("/database")
    public ResponseEntity<Object> saveDatabaseSettings(@RequestBody DatabaseSettingsRequest request,
                                                       HttpServletRequest httpRequest) {
        if (!isAllowed(httpRequest)) {
            return forbidden();
        }
        if (ApplicationBootstrap.isRestartPending()) {
            return conflict("Un redémarrage est déjà en cours. Patientez avant de modifier la configuration.");
        }

        Properties updated = merge(request, DatabaseSettingsFile.load());

        String validationError = validate(updated);
        if (validationError != null) {
            return badRequest(validationError);
        }

        String connectionError = testPostgresConnection(updated);
        if (connectionError != null) {
            return badRequest(connectionError);
        }

        DatabaseSettingsFile.save(updated);
        if (!ApplicationBootstrap.scheduleRestart()) {
            return conflict("Un redémarrage est déjà en cours. Patientez avant de modifier la configuration.");
        }
        log.info("Paramètres de connexion enregistrés ; redémarrage de l'application planifié");

        return ResponseEntity.accepted()
                .body(Map.of("message", "Configuration enregistrée. Redémarrage en cours."));
    }

    private boolean isAllowed(HttpServletRequest request) {
        if (!setupMode) {
            // En mode normal, SecurityConfig exige déjà le rôle ADMIN.
            return true;
        }
        try {
            return InetAddress.getByName(request.getRemoteAddr()).isLoopbackAddress();
        } catch (UnknownHostException e) {
            return false;
        }
    }

    static Properties merge(DatabaseSettingsRequest request, Properties current) {
        Properties props = new Properties();
        props.setProperty(DatabaseSettingsFile.KEY_DB_URL, trim(request.dbUrl()));
        props.setProperty(DatabaseSettingsFile.KEY_DB_USERNAME, trim(request.dbUsername()));
        props.setProperty(DatabaseSettingsFile.KEY_DB_PASSWORD,
                keepIfBlank(request.dbPassword(), current.getProperty(DatabaseSettingsFile.KEY_DB_PASSWORD)));
        props.setProperty(DatabaseSettingsFile.KEY_REDIS_HOST, trim(request.redisHost()));
        props.setProperty(DatabaseSettingsFile.KEY_REDIS_PORT, trim(request.redisPort()));
        props.setProperty(DatabaseSettingsFile.KEY_REDIS_PASSWORD,
                keepIfBlank(request.redisPassword(), current.getProperty(DatabaseSettingsFile.KEY_REDIS_PASSWORD)));
        props.setProperty(DatabaseSettingsFile.KEY_REDIS_TIMEOUT,
                blankToDefault(request.redisTimeout(), DEFAULT_REDIS_TIMEOUT));
        props.setProperty(DatabaseSettingsFile.KEY_SERVER_PORT,
                current.getProperty(DatabaseSettingsFile.KEY_SERVER_PORT, DEFAULT_SERVER_PORT));
        return props;
    }

    static String validate(Properties props) {
        if (!props.getProperty(DatabaseSettingsFile.KEY_DB_URL).startsWith(JDBC_POSTGRES_PREFIX)) {
            return "L'URL doit commencer par " + JDBC_POSTGRES_PREFIX;
        }
        if (props.getProperty(DatabaseSettingsFile.KEY_DB_USERNAME).isEmpty()) {
            return "L'utilisateur PostgreSQL est obligatoire.";
        }
        if (props.getProperty(DatabaseSettingsFile.KEY_REDIS_HOST).isEmpty()) {
            return "L'hôte Redis est obligatoire.";
        }
        if (!isValidPort(props.getProperty(DatabaseSettingsFile.KEY_REDIS_PORT))) {
            return "Le port Redis doit être un nombre entre 1 et 65535.";
        }
        return null;
    }

    /** Retourne null si la connexion réussit, sinon le message d'erreur à afficher. */
    private static String testPostgresConnection(Properties props) {
        DriverManager.setLoginTimeout(CONNECTION_TIMEOUT_SECONDS);
        try (Connection connection = DriverManager.getConnection(
                props.getProperty(DatabaseSettingsFile.KEY_DB_URL),
                props.getProperty(DatabaseSettingsFile.KEY_DB_USERNAME),
                props.getProperty(DatabaseSettingsFile.KEY_DB_PASSWORD))) {
            return connection.isValid(CONNECTION_TIMEOUT_SECONDS)
                    ? null
                    : "La connexion PostgreSQL a été refusée.";
        } catch (SQLException e) {
            return "Connexion PostgreSQL impossible : " + e.getMessage();
        }
    }

    private static boolean isValidPort(String value) {
        try {
            int port = Integer.parseInt(value);
            return port >= 1 && port <= 65535;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static String keepIfBlank(String value, String existing) {
        String trimmed = trim(value);
        return trimmed.isEmpty() ? (existing == null ? "" : existing) : trimmed;
    }

    private static String blankToDefault(String value, String defaultValue) {
        String trimmed = trim(value);
        return trimmed.isEmpty() ? defaultValue : trimmed;
    }

    private static ResponseEntity<Object> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("message", "Configuration accessible uniquement depuis cet ordinateur."));
    }

    private static ResponseEntity<Object> badRequest(String message) {
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }

    private static ResponseEntity<Object> conflict(String message) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", message));
    }

    public record SetupStatus(boolean needsSetup) {
    }

    public record DatabaseSettingsRequest(
            String dbUrl,
            String dbUsername,
            String dbPassword,
            String redisHost,
            String redisPort,
            String redisPassword,
            String redisTimeout) {
    }

    /** Vue sans mots de passe : seul un indicateur de présence est renvoyé. */
    public record DatabaseSettingsView(
            String dbUrl,
            String dbUsername,
            boolean dbPasswordSet,
            String redisHost,
            String redisPort,
            boolean redisPasswordSet,
            String redisTimeout) {

        static DatabaseSettingsView from(Properties props) {
            return new DatabaseSettingsView(
                    props.getProperty(DatabaseSettingsFile.KEY_DB_URL, ""),
                    props.getProperty(DatabaseSettingsFile.KEY_DB_USERNAME, ""),
                    !props.getProperty(DatabaseSettingsFile.KEY_DB_PASSWORD, "").isEmpty(),
                    props.getProperty(DatabaseSettingsFile.KEY_REDIS_HOST, ""),
                    props.getProperty(DatabaseSettingsFile.KEY_REDIS_PORT, ""),
                    !props.getProperty(DatabaseSettingsFile.KEY_REDIS_PASSWORD, "").isEmpty(),
                    props.getProperty(DatabaseSettingsFile.KEY_REDIS_TIMEOUT, DEFAULT_REDIS_TIMEOUT));
        }
    }
}
