package com.afriklonnya.sfe.dev.backend.setup;

import com.afriklonnya.sfe.dev.backend.setup.SetupController.DatabaseSettingsRequest;
import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class SetupControllerValidationTest {

    private static DatabaseSettingsRequest request(String dbPassword, String redisPassword) {
        return new DatabaseSettingsRequest(
                "jdbc:postgresql://localhost:5432/afriklonnya_sfe_db",
                "sfe_user",
                dbPassword,
                "localhost",
                "6379",
                redisPassword,
                "");
    }

    @Test
    void mot_de_passe_vide_conserve_la_valeur_existante() {
        Properties current = new Properties();
        current.setProperty(DatabaseSettingsFile.KEY_DB_PASSWORD, "secret-existant");
        current.setProperty(DatabaseSettingsFile.KEY_REDIS_PASSWORD, "redis-existant");

        Properties merged = SetupController.merge(request("", "  "), current);

        assertThat(merged.getProperty(DatabaseSettingsFile.KEY_DB_PASSWORD)).isEqualTo("secret-existant");
        assertThat(merged.getProperty(DatabaseSettingsFile.KEY_REDIS_PASSWORD)).isEqualTo("redis-existant");
    }

    @Test
    void nouveau_mot_de_passe_remplace_l_ancien_et_timeout_vide_prend_la_valeur_par_defaut() {
        Properties current = new Properties();
        current.setProperty(DatabaseSettingsFile.KEY_DB_PASSWORD, "ancien");

        Properties merged = SetupController.merge(request("nouveau", ""), current);

        assertThat(merged.getProperty(DatabaseSettingsFile.KEY_DB_PASSWORD)).isEqualTo("nouveau");
        assertThat(merged.getProperty(DatabaseSettingsFile.KEY_REDIS_TIMEOUT)).isEqualTo("2000ms");
        assertThat(merged.getProperty(DatabaseSettingsFile.KEY_SERVER_PORT)).isEqualTo("8099");
    }

    @Test
    void configuration_valide_n_a_pas_d_erreur() {
        Properties merged = SetupController.merge(request("x", ""), new Properties());
        assertThat(SetupController.validate(merged)).isNull();
    }

    @Test
    void url_non_postgresql_est_refusee() {
        Properties merged = SetupController.merge(new DatabaseSettingsRequest(
                "mysql://localhost/db", "u", "p", "localhost", "6379", "", "2000ms"), new Properties());
        assertThat(SetupController.validate(merged)).contains("jdbc:postgresql://");
    }

    @Test
    void utilisateur_vide_est_refuse() {
        Properties merged = SetupController.merge(new DatabaseSettingsRequest(
                "jdbc:postgresql://localhost/db", " ", "p", "localhost", "6379", "", "2000ms"), new Properties());
        assertThat(SetupController.validate(merged)).contains("utilisateur");
    }

    @Test
    void port_redis_hors_plage_ou_non_numerique_est_refuse() {
        for (String port : new String[]{"0", "65536", "abc", ""}) {
            Properties merged = SetupController.merge(new DatabaseSettingsRequest(
                    "jdbc:postgresql://localhost/db", "u", "p", "localhost", port, "", "2000ms"), new Properties());
            assertThat(SetupController.validate(merged)).as("port=%s", port).contains("port Redis");
        }
    }
}
