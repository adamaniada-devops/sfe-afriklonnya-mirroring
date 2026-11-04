package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.entities.LicenseEntity;
import com.afriklonnya.sfe.dev.backend.enums.NotificationType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Règles de palier des alertes de licence (sans contexte Spring ni base). */
class LicenseExpiryAlertRulesTest {

    private final LicenseExpiryNotificationService service =
            new LicenseExpiryNotificationService(null, null, null, null);

    private LicenseEntity licenseExpiring(LocalDate expiry) {
        LicenseEntity license = new LicenseEntity();
        license.setId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
        license.setExpiryDate(expiry);
        license.setTaxpayerName("ACME");
        return license;
    }

    @Test
    void jourMemeEtExpiree() {
        LicenseEntity l = licenseExpiring(LocalDate.of(2026, 11, 4));
        assertEquals(NotificationType.LICENSE_EXPIRES_TODAY, service.buildAlert(l, 0).type());
        assertEquals(NotificationType.LICENSE_EXPIRED, service.buildAlert(l, -1).type());
        assertNull(service.buildAlert(l, -31));
    }

    @Test
    void palierLePlusProcheAuRattrapage() {
        LicenseEntity l = licenseExpiring(LocalDate.of(2026, 12, 4));
        // 29 jours restants : palier J-30 (rattrapage si l'alerte J-30 a été manquée)
        assertEquals("LICENSE_EXPIRING:00000000-0000-0000-0000-000000000001:J-30",
                service.buildAlert(l, 29).dedupKey());
        assertEquals("LICENSE_EXPIRING:00000000-0000-0000-0000-000000000001:J-1",
                service.buildAlert(l, 1).dedupKey());
        assertNull(service.buildAlert(l, 61));
    }
}
