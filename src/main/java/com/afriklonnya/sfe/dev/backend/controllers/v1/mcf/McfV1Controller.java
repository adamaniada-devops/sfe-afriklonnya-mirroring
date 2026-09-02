package com.afriklonnya.sfe.dev.backend.controllers.v1.mcf;

import com.afriklonnya.sfe.dev.backend.services.v1.McfCommunicationV1Service;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;

@RestController
@RequestMapping("/v1/sfe/mcf")
@RequiredArgsConstructor
@Tag(name = "Certification & Rapports SFE-MCF", description = "API d'interaction réglementaire DGI (Burkina Faso)")
public class McfV1Controller {

    private static final Logger log = LoggerFactory.getLogger(McfV1Controller.class);
    private final McfCommunicationV1Service mcfService;

    // État de blocage par défaut : sécurité maximale au démarrage
    private boolean systemAlertActive = true;

    @PostConstruct
    public void initSchedulerState() {
        log.info("Initialisation du contrôleur MCF...");
        triggerManualCheck();
    }

    /**
     * Vérification quotidienne à 07h00 AM de l'état de synchronisation du MCF (§2.31)
     */
    @Scheduled(cron = "0 0 7 * * ?")
    public void checkMcfSynchronizationAge() {
        if (!mcfService.isMcfConnected()) {
            this.systemAlertActive = true;
            log.error("ALERTE : MCF injoignable, verrouillage activé.");
            return;
        }

        try {
            var lastAudit = mcfService.getLastRemoteAuditDate();
            long daysSinceLastAudit = ChronoUnit.DAYS.between(lastAudit, java.time.LocalDate.now());

            if (daysSinceLastAudit > 7) {
                this.systemAlertActive = true;
                log.error("ALERTE CRITIQUE [DGI §2.31] : Audit distant dépassé ({} jours).", daysSinceLastAudit);
            } else {
                this.systemAlertActive = false;
                log.info("Vérification réglementaire OK (Audit il y a {} jours).", daysSinceLastAudit);
            }
        } catch (Exception e) {
            this.systemAlertActive = true;
            log.error("ALERTE : Erreur de communication lors de la vérification DGI : {}", e.getMessage());
        }
    }

    public boolean isSystemAlertActive() {
        return this.systemAlertActive;
    }

    @PostMapping("/certify")
    public ResponseEntity<?> certifyInvoice(@RequestBody String invoiceJson) {
        if (isSystemAlertActive()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Émission bloquée : MCF non synchronisé (Exigence DGI §2.31)."));
        }

        try {
            String response = mcfService.sendInvoiceToMcf(invoiceJson);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Échec transaction fiscale : " + e.getMessage()));
        }
    }

    @GetMapping("/reports/{type}")
    public ResponseEntity<?> getMcfReport(@PathVariable String type) {
        // Validation stricte des types de rapports autorisés
        if (!type.matches("(?i)^[XZA]$")) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Types autorisés : X, Z, A."));
        }
        
        try {
            // Appel via le service qui gère maintenant le mapping hexadécimal des commandes
            String reportJson = mcfService.executeMcfReport(type.toUpperCase());
            return ResponseEntity.ok(reportJson);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Erreur extraction rapport : " + e.getMessage()));
        }
    }

    @Operation(summary = "Statut connexion et verrouillage")
    @GetMapping("/status")
    public ResponseEntity<?> getMcfStatus() {
        boolean isOnline = mcfService.isMcfConnected();
        return ResponseEntity.ok(Map.of(
                "connected", isOnline,
                "system_blocked", isSystemAlertActive(),
                "timestamp", LocalDateTime.now().toString()
        ));
    }

    public void triggerManualCheck() {
        log.info("Vérification manuelle déclenchée.");
        checkMcfSynchronizationAge();
    }
}
