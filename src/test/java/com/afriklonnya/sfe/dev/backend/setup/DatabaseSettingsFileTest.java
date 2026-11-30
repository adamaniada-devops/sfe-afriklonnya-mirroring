package com.afriklonnya.sfe.dev.backend.setup;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatabaseSettingsFileTest {

    @TempDir
    Path tempDir;

    @Test
    void chemin_utilise_la_variable_de_surcharge_en_priorite() {
        Path path = DatabaseSettingsFile.resolvePath("/custom/config.properties", "C:\\AppData", "/home/x");
        assertThat(path).isEqualTo(Paths.get("/custom/config.properties"));
    }

    @Test
    void chemin_utilise_appdata_puis_le_dossier_personnel() {
        assertThat(DatabaseSettingsFile.resolvePath(null, Paths.get("appdata").toString(), "/home/x"))
                .isEqualTo(Paths.get("appdata", "sfe-backend", "config.properties"));
        assertThat(DatabaseSettingsFile.resolvePath(" ", "", "/home/x"))
                .isEqualTo(Paths.get("/home/x", ".sfe-backend", "config.properties"));
    }

    @Test
    void fichier_absent_donne_des_proprietes_vides() {
        Properties props = DatabaseSettingsFile.load(tempDir.resolve("absent.properties"));
        assertThat(props.isEmpty()).isTrue();
    }

    @Test
    void aller_retour_conserve_les_valeurs_et_les_caracteres_speciaux() {
        Path file = tempDir.resolve("sub").resolve("config.properties");
        Properties written = new Properties();
        written.setProperty(DatabaseSettingsFile.KEY_DB_URL, "jdbc:postgresql://localhost:5432/db");
        written.setProperty(DatabaseSettingsFile.KEY_DB_PASSWORD, "p@ss:w=rd#é");

        DatabaseSettingsFile.save(file, written);
        Properties read = DatabaseSettingsFile.load(file);

        assertThat(read.getProperty(DatabaseSettingsFile.KEY_DB_URL))
                .isEqualTo("jdbc:postgresql://localhost:5432/db");
        assertThat(read.getProperty(DatabaseSettingsFile.KEY_DB_PASSWORD)).isEqualTo("p@ss:w=rd#é");
    }

    @Test
    void ecriture_remplace_l_ancien_contenu_sans_fichier_temporaire_restant() throws Exception {
        Path file = tempDir.resolve("config.properties");
        Properties first = new Properties();
        first.setProperty(DatabaseSettingsFile.KEY_REDIS_HOST, "ancien");
        DatabaseSettingsFile.save(file, first);

        Properties second = new Properties();
        second.setProperty(DatabaseSettingsFile.KEY_REDIS_HOST, "nouveau");
        DatabaseSettingsFile.save(file, second);

        assertThat(DatabaseSettingsFile.load(file).getProperty(DatabaseSettingsFile.KEY_REDIS_HOST))
                .isEqualTo("nouveau");
        try (var files = Files.list(tempDir)) {
            assertThat(files.filter(p -> p.getFileName().toString().endsWith(".tmp"))).isEmpty();
        }
    }

    @Test
    void fichier_illisible_leve_une_erreur_explicite() throws Exception {
        Path file = tempDir.resolve("config.properties");
        Files.writeString(file, "clef-sans-valeur\\u00", java.nio.charset.StandardCharsets.UTF_8);

        assertThatThrownBy(() -> DatabaseSettingsFile.load(file))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Lecture impossible");
    }
}
