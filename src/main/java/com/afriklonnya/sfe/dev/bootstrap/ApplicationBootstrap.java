package com.afriklonnya.sfe.dev.bootstrap;

import com.afriklonnya.sfe.dev.backend.Application;
import com.afriklonnya.sfe.dev.backend.setup.DatabaseSettingsFile;
import io.github.cdimascio.dotenv.Dotenv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Cycle de vie du backend : choix entre mode normal (base configurée) et mode
 * configuration initiale (setup), et redémarrage du contexte après modification
 * des paramètres.
 *
 * <p>Priorité des valeurs : variables d'environnement réelles, puis fichier de
 * configuration saisi dans l'interface, puis fichier {@code .env}.</p>
 */
public final class ApplicationBootstrap {

    private static final Logger LOGGER = LoggerFactory.getLogger(ApplicationBootstrap.class);

    private static final String KEY_DB_URL = DatabaseSettingsFile.KEY_DB_URL;
    private static final String KEY_SERVER_PORT = DatabaseSettingsFile.KEY_SERVER_PORT;
    private static final String DEFAULT_SERVER_PORT = "8099";
    private static final long RESTART_DELAY_MS = 1500L;

    /** Clés vides posées en mode setup pour que les placeholders de application.properties se résolvent. */
    private static final String[] SETUP_PLACEHOLDER_KEYS = {
            DatabaseSettingsFile.KEY_DB_USERNAME, DatabaseSettingsFile.KEY_DB_PASSWORD,
            DatabaseSettingsFile.KEY_REDIS_HOST, DatabaseSettingsFile.KEY_REDIS_PORT,
            DatabaseSettingsFile.KEY_REDIS_PASSWORD, DatabaseSettingsFile.KEY_REDIS_TIMEOUT,
            KEY_DB_URL
    };

    private static final Map<String, String> dotenvValues = new HashMap<>();
    private static final Set<String> fileAppliedKeys = new HashSet<>();
    private static final Set<String> setupManagedKeys = new HashSet<>();
    private static final AtomicBoolean restartPending = new AtomicBoolean(false);

    private static volatile ConfigurableApplicationContext context;
    private static volatile String[] launchArgs = new String[0];

    private ApplicationBootstrap() {
    }

    /** Démarrage initial, appelé depuis {@code Application.main}. */
    public static synchronized void start(String[] args) {
        launchArgs = args.clone();
        loadDotenv();
        applySettings();
        startContext();
    }

    /** Ferme le contexte courant, relit les paramètres et redémarre. */
    public static synchronized void restart() {
        ConfigurableApplicationContext current = context;
        context = null;
        if (current != null) {
            current.close();
        }
        applySettings();
        startContext();
    }

    /** Vrai si un redémarrage est planifié ou en cours. */
    public static boolean isRestartPending() {
        return restartPending.get();
    }

    /**
     * Planifie un redémarrage après un court délai, pour laisser la réponse HTTP partir
     * avant la fermeture du serveur. Un seul redémarrage à la fois.
     *
     * @return false si un redémarrage était déjà planifié
     */
    public static boolean scheduleRestart() {
        if (!restartPending.compareAndSet(false, true)) {
            return false;
        }
        Thread thread = new Thread(() -> {
            try {
                Thread.sleep(RESTART_DELAY_MS);
                restart();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException e) {
                LOGGER.error("Redémarrage de l'application échoué : {}", e.getMessage(), e);
            } finally {
                restartPending.set(false);
            }
        }, "sfe-restart");
        thread.start();
        return true;
    }

    private static void startContext() {
        if (isDatabaseConfigured()) {
            try {
                context = SpringApplication.run(Application.class, launchArgs);
                return;
            } catch (RuntimeException e) {
                // Repli : l'utilisateur peut corriger les paramètres depuis la page de configuration.
                LOGGER.error("Démarrage en mode normal impossible, passage en configuration initiale : {}",
                        e.getMessage(), e);
            }
        }
        context = startSetupMode();
    }

    private static ConfigurableApplicationContext startSetupMode() {
        LOGGER.warn("Base de données non configurée : mode configuration initiale. "
                + "Ouvrez /setup dans le navigateur de cet ordinateur.");
        for (String key : SETUP_PLACEHOLDER_KEYS) {
            if (resolve(key) == null) {
                setManaged(key, "");
            }
        }
        return new SpringApplicationBuilder(SetupApplication.class)
                .properties("sfe.setup-mode=true")
                .run(launchArgs);
    }

    /**
     * Recalcule les propriétés système dans cet ordre : retrait des valeurs posées
     * précédemment, restauration du {@code .env}, puis application du fichier de configuration.
     * Une variable d'environnement réelle n'est jamais modifiée.
     */
    private static void applySettings() {
        for (String key : fileAppliedKeys) {
            if (System.getenv(key) != null) {
                continue;
            }
            String dotenvValue = dotenvValues.get(key);
            if (dotenvValue != null) {
                System.setProperty(key, dotenvValue);
            } else {
                System.clearProperty(key);
            }
        }
        fileAppliedKeys.clear();

        for (String key : setupManagedKeys) {
            if (System.getenv(key) == null) {
                System.clearProperty(key);
            }
        }
        setupManagedKeys.clear();

        Properties props;
        try {
            props = DatabaseSettingsFile.load();
        } catch (IllegalStateException e) {
            LOGGER.error("Fichier de configuration illisible, il est ignoré : {}", e.getMessage());
            return;
        }
        for (String key : props.stringPropertyNames()) {
            if (System.getenv(key) == null) {
                System.setProperty(key, props.getProperty(key));
                fileAppliedKeys.add(key);
            }
        }

        // server.port=${SERVER_PORT} doit toujours être résolu, sinon le démarrage échoue.
        String port = resolve(KEY_SERVER_PORT);
        if (port == null) {
            setManaged(KEY_SERVER_PORT, DEFAULT_SERVER_PORT);
        } else if (!isValidPort(port)) {
            LOGGER.warn("SERVER_PORT invalide ({}), valeur par défaut {} utilisée", port, DEFAULT_SERVER_PORT);
            setManaged(KEY_SERVER_PORT, DEFAULT_SERVER_PORT);
        }
    }

    private static boolean isValidPort(String value) {
        try {
            int port = Integer.parseInt(value.trim());
            return port >= 1 && port <= 65535;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static void setManaged(String key, String value) {
        System.setProperty(key, value);
        setupManagedKeys.add(key);
    }

    private static boolean isDatabaseConfigured() {
        String url = resolve(KEY_DB_URL);
        return url != null && !url.isBlank();
    }

    private static String resolve(String key) {
        String value = System.getProperty(key);
        return value != null ? value : System.getenv(key);
    }

    private static void loadDotenv() {
        try {
            Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();
            dotenv.entries().forEach(entry -> {
                dotenvValues.put(entry.getKey(), entry.getValue());
                if (System.getenv(entry.getKey()) == null && System.getProperty(entry.getKey()) == null) {
                    System.setProperty(entry.getKey(), entry.getValue());
                }
            });
        } catch (Exception e) {
            LOGGER.warn("Impossible de charger le fichier .env : {}", e.getMessage());
        }
    }
}
