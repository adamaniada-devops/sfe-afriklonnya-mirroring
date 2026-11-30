package com.afriklonnya.sfe.dev.backend.setup;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Properties;

/**
 * Fichier local de configuration (profil utilisateur) contenant les paramètres
 * de connexion PostgreSQL et Redis saisis depuis l'interface.
 *
 * <p>Les clés portent les mêmes noms que les variables d'environnement, afin que
 * {@code application.properties} les résolve sans modification.</p>
 */
public final class DatabaseSettingsFile {

    public static final String KEY_SERVER_PORT = "SERVER_PORT";
    public static final String KEY_DB_URL = "DB_URL";
    public static final String KEY_DB_USERNAME = "DB_USERNAME";
    public static final String KEY_DB_PASSWORD = "DB_PASSWORD";
    public static final String KEY_REDIS_HOST = "REDIS_HOST";
    public static final String KEY_REDIS_PORT = "REDIS_PORT";
    public static final String KEY_REDIS_PASSWORD = "REDIS_PASSWORD";
    public static final String KEY_REDIS_TIMEOUT = "REDIS_TIMEOUT";

    private static final String ENV_CONFIG_FILE = "SFE_CONFIG_FILE";
    private static final String ENV_APP_DATA = "APPDATA";
    private static final String APP_DIR = "sfe-backend";
    private static final String FILE_NAME = "config.properties";
    private static final String TEMP_SUFFIX = ".tmp";
    private static final String HEADER =
            "Configuration SFE backend. Contient des mots de passe : ne pas partager ni commiter.";

    private DatabaseSettingsFile() {
    }

    /** Chemin du fichier de l'utilisateur courant. */
    public static Path path() {
        return resolvePath(System.getenv(ENV_CONFIG_FILE), System.getenv(ENV_APP_DATA),
                System.getProperty("user.home"));
    }

    /**
     * Priorité : variable {@code SFE_CONFIG_FILE}, puis {@code %APPDATA%\sfe-backend\config.properties},
     * puis {@code <home>/.sfe-backend/config.properties}.
     */
    static Path resolvePath(String overrideFile, String appData, String userHome) {
        if (overrideFile != null && !overrideFile.isBlank()) {
            return Paths.get(overrideFile);
        }
        if (appData != null && !appData.isBlank()) {
            return Paths.get(appData, APP_DIR, FILE_NAME);
        }
        return Paths.get(userHome, "." + APP_DIR, FILE_NAME);
    }

    /** Paramètres enregistrés, ou propriétés vides si le fichier n'existe pas. */
    public static Properties load() {
        return load(path());
    }

    /**
     * Lit un fichier de paramètres.
     *
     * @throws IllegalStateException si le fichier existe mais ne peut pas être lu ou analysé
     */
    public static Properties load(Path file) {
        Properties props = new Properties();
        if (!Files.isRegularFile(file)) {
            return props;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            props.load(reader);
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("Lecture impossible du fichier de configuration : " + file, e);
        }
        return props;
    }

    /** Écrit les paramètres dans le fichier courant. */
    public static void save(Properties props) {
        save(path(), props);
    }

    /**
     * Écriture atomique : le contenu est écrit dans un fichier temporaire puis déplacé,
     * si bien qu'un arrêt en cours d'écriture ne laisse jamais un fichier tronqué.
     */
    public static void save(Path file, Properties props) {
        Path tmp = null;
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            tmp = Files.createTempFile(parent, FILE_NAME, TEMP_SUFFIX);
            restrictToOwner(tmp);
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                props.store(writer, HEADER);
            }
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Écriture impossible du fichier de configuration : " + file, e);
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {
                    // Fichier temporaire restant : sans conséquence sur la configuration.
                }
            }
        }
    }

    /** Droits 600 sur les systèmes POSIX ; sous Windows, les ACL du profil utilisateur s'appliquent. */
    private static void restrictToOwner(Path file) throws IOException {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException ignored) {
            // Système de fichiers sans permissions POSIX.
        }
    }
}
