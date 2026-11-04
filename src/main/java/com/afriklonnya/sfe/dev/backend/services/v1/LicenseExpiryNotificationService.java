package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.entities.LicenseEntity;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.entities.User;
import com.afriklonnya.sfe.dev.backend.enums.NotificationType;
import com.afriklonnya.sfe.dev.backend.repositories.LicenseRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import com.afriklonnya.sfe.dev.backend.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Alertes programmées avant l'expiration d'une licence, pour que le contribuable ne soit pas
 * surpris par un blocage de l'application.
 * <p>
 * Paliers : J-60, J-30, J-15, J-7, J-3, J-1, le jour même, puis une alerte « expirée » pendant 30 jours.
 * <p>
 * Robustesse : chaque palier est envoyé une seule fois par utilisateur (clé de déduplication). Si le
 * serveur était arrêté le jour du palier, le palier suivant (le plus proche) est envoyé au rattrapage,
 * car la fenêtre de rattrapage est calculée à partir du nombre de jours restants.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LicenseExpiryNotificationService {

    /** Paliers en jours avant expiration, du plus lointain au plus proche. */
    static final int[] WARNING_THRESHOLDS_DAYS = {60, 30, 15, 7, 3, 1};
    private static final int EXPIRED_NOTICE_DAYS = 30;
    private static final DateTimeFormatter DATE_FR = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRENCH);

    private final LicenseRepository licenseRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final UserRepository userRepository;
    private final NotificationV1Service notificationService;

    @Value("${sfe.license.expiry-zone:Africa/Porto-Novo}")
    private String zoneId;

    /** Tous les jours à 08h00 (fuseau configurable). Paramétrable via sfe.license.expiry-cron. */
    @Scheduled(cron = "${sfe.license.expiry-cron:0 0 8 * * *}",
            zone = "${sfe.license.expiry-zone:Africa/Porto-Novo}")
    public void notifyExpiringLicenses() {
        runCheck(LocalDate.now(java.time.ZoneId.of(zoneId)));
    }

    /** Point d'entrée testable : traite les licences à la date donnée. */
    public int runCheck(LocalDate today) {
        List<LicenseEntity> licenses = licenseRepository.findExpiringBetween(
                today.minusDays(EXPIRED_NOTICE_DAYS), today.plusDays(WARNING_THRESHOLDS_DAYS[0]));

        int sent = 0;
        for (LicenseEntity license : licenses) {
            Optional<Taxpayer> taxpayer = taxpayerRepository.findByIfu(license.getTaxpayerIfu());
            if (taxpayer.isEmpty()) {
                continue;
            }
            sent += notifyLicenseHolders(license, taxpayer.get(), today);
        }
        if (sent > 0) {
            log.info("Alertes d'expiration de licence envoyées : {}", sent);
        }
        return sent;
    }

    private int notifyLicenseHolders(LicenseEntity license, Taxpayer taxpayer, LocalDate today) {
        long daysLeft = ChronoUnit.DAYS.between(today, license.getExpiryDate());
        Alert alert = buildAlert(license, daysLeft);
        if (alert == null) {
            return 0;
        }

        List<User> users = userRepository.findActiveUsersByTaxpayer(taxpayer.getId());
        int count = 0;
        for (User user : users) {
            if (notificationService.notifyUser(user, taxpayer, alert.type(), alert.title(),
                    alert.message(), license.getId(), alert.dedupKey())) {
                count++;
            }
        }
        return count;
    }

    /** Détermine le message à envoyer pour un nombre de jours restants donné, ou {@code null}. */
    Alert buildAlert(LicenseEntity license, long daysLeft) {
        String expiry = license.getExpiryDate().format(DATE_FR);
        String id = license.getId().toString();

        if (daysLeft < 0) {
            if (-daysLeft > EXPIRED_NOTICE_DAYS) {
                return null;
            }
            return new Alert(NotificationType.LICENSE_EXPIRED, "Licence expirée",
                    "La licence de " + license.getTaxpayerName() + " a expiré le " + expiry
                            + ". Renouvelez-la pour éviter le blocage de l'application.",
                    "LICENSE_EXPIRED:" + id);
        }
        if (daysLeft == 0) {
            return new Alert(NotificationType.LICENSE_EXPIRES_TODAY, "Licence expire aujourd'hui",
                    "La licence de " + license.getTaxpayerName() + " expire aujourd'hui (" + expiry
                            + "). Renouvelez-la maintenant.",
                    "LICENSE_EXPIRES_TODAY:" + id);
        }
        // Palier le plus proche englobant les jours restants (rattrapage si une alerte a été manquée)
        Integer bucket = null;
        for (int threshold : WARNING_THRESHOLDS_DAYS) {
            if (daysLeft <= threshold) {
                bucket = threshold;
            }
        }
        if (bucket == null) {
            return null;
        }
        return new Alert(NotificationType.LICENSE_EXPIRING, "Licence bientôt expirée",
                "La licence de " + license.getTaxpayerName() + " expire dans " + daysLeft
                        + " jour(s), le " + expiry + ". Pensez à la renouveler.",
                "LICENSE_EXPIRING:" + id + ":J-" + bucket);
    }

    record Alert(NotificationType type, String title, String message, String dedupKey) {
    }
}
