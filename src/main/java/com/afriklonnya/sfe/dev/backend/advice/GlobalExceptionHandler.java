package com.afriklonnya.sfe.dev.backend.advice;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonMappingException.Reference;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import jakarta.mail.MessagingException;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ValidationException;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.connector.ClientAbortException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.mail.MailException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.orm.jpa.JpaObjectRetrievalFailureException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AccountExpiredException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

        // =====================================================================================
        // STRUCTURES DE RÉPONSE
        // =====================================================================================

        @Data
        @NoArgsConstructor
        @AllArgsConstructor
        public static class ErrorResponse {
                private LocalDateTime timestamp = LocalDateTime.now(ZoneOffset.UTC);
                private int status;
                private String error;
                private String message;
                private String path;

                public ErrorResponse(int status, String error, String message, String path) {
                        this.status = status;
                        this.error = error;
                        this.message = message;
                        this.path = path;
                }
        }

        @Data
        @EqualsAndHashCode(callSuper = true)
        @NoArgsConstructor
        @AllArgsConstructor
        public static class ValidationErrorResponse extends ErrorResponse {
                private Map<String, String> fieldErrors;

                public ValidationErrorResponse(int status, String error, String message, String path, Map<String, String> fieldErrors) {
                        super(status, error, message, path);
                        this.fieldErrors = fieldErrors;
                }
        }

        // =====================================================================================
        // MÉTHODES UTILITAIRES
        // =====================================================================================

        private ResponseEntity<ErrorResponse> buildError(HttpStatus status, String error, String message, HttpServletRequest request) {
                ErrorResponse body = new ErrorResponse(status.value(), error, message, request.getMethod() + " " + request.getRequestURI());
                return new ResponseEntity<>(body, status);
        }

        private ResponseEntity<ValidationErrorResponse> buildValidationError(HttpStatus status, String error, String message, HttpServletRequest request, Map<String, String> fieldErrors) {
                ValidationErrorResponse body = new ValidationErrorResponse(status.value(), error, message, request.getMethod() + " " + request.getRequestURI(), fieldErrors);
                return new ResponseEntity<>(body, status);
        }

        // =====================================================================================
        // CLASSIFICATION DES ERREURS DE LICENCE
        // =====================================================================================

        /** Résultat de la classification d'une erreur de licence. */
        private record LicenseErrorInfo(HttpStatus status, String title, String message) {}

        /**
         * Classe une erreur de licence à partir du message brut, pour renvoyer un statut HTTP
         * et un libellé adaptés au cas réel.
         */
        private LicenseErrorInfo classifyLicenseError(String rawMessage) {
                String msg = rawMessage == null ? "" : rawMessage;
                String lower = msg.toLowerCase();

                // --- 400 Bad Request : clé malformée ---
                if (lower.contains("clé vide")
                        || lower.contains("clé nulle")
                        || lower.contains("token invalide")
                        || lower.contains("token trop court")
                        || lower.contains("payload invalide")
                        || lower.contains("base64url invalide")
                        || lower.contains("version de payload non supportée")) {
                        return new LicenseErrorInfo(
                                HttpStatus.BAD_REQUEST,
                                "Clé de licence invalide",
                                "La clé de licence fournie est malformée ou incomplète.");
                }

                // --- 401 Unauthorized : signature invalide, clé non reconnue ---
                if (lower.contains("signature invalide")
                        || lower.contains("clé non reconnue")
                        || lower.contains("licence corrompue")) {
                        return new LicenseErrorInfo(
                                HttpStatus.UNAUTHORIZED,
                                "Licence non reconnue",
                                "La signature de la licence est invalide. La clé n'a pas été émise par cet organisme "
                                        + "ou a été altérée.");
                }

                // --- 409 Conflict : déjà activée ---
                if (lower.contains("déjà activée")) {
                        return new LicenseErrorInfo(
                                HttpStatus.CONFLICT,
                                "Licence déjà activée",
                                "Cette licence a déjà été activée. Une licence ne peut être activée qu'une seule fois.");
                }

                // --- 410 Gone : expirée ou fenêtre d'activation dépassée ---
                if (lower.contains("délai d'activation dépassé")
                        || lower.contains("fenêtre d'activation dépassée")) {
                        return new LicenseErrorInfo(
                                HttpStatus.GONE,
                                "Délai d'activation dépassé",
                                "Le délai d'activation d'1 heure après émission est écoulé. "
                                        + "Cette licence est définitivement inutilisable. Demandez-en une nouvelle.");
                }
                if (lower.contains("licence a expiré")
                        || lower.contains("licence expirée")) {
                        return new LicenseErrorInfo(
                                HttpStatus.GONE,
                                "Licence expirée",
                                "La date d'expiration de cette licence est dépassée.");
                }

                // --- 403 Forbidden : révoquée, aucune licence active ---
                if (lower.contains("révoquée")
                        || lower.contains("aucune licence active")) {
                        return new LicenseErrorInfo(
                                HttpStatus.FORBIDDEN,
                                "Licence non valide",
                                msg);
                }

                // --- 500 : erreur de configuration côté serveur ---
                if (lower.contains("clé privée n'est pas chargée")
                        || lower.contains("configuration cryptographique invalide")
                        || lower.contains("hors plage uint32")
                        || lower.contains("signature ed25519 de taille inattendue")) {
                        return new LicenseErrorInfo(
                                HttpStatus.INTERNAL_SERVER_ERROR,
                                "Erreur de configuration",
                                "Le service de licence est mal configuré. Contactez un administrateur.");
                }

                // --- Défaut : 400 générique ---
                return new LicenseErrorInfo(
                        HttpStatus.BAD_REQUEST,
                        "Erreur de licence",
                        msg.isBlank() ? "Impossible de traiter la licence." : msg);
        }

        /** Détermine si un message d'exception concerne une licence ou une clé de licence. */
        private boolean isLicenseRelated(String message) {
                if (message == null) return false;
                String lower = message.toLowerCase();
                return lower.contains("licence")
                        || lower.contains("clé de licence")
                        || lower.contains("licensekey")
                        || lower.contains("base64url")
                        || lower.contains("signature invalide")
                        || lower.contains("token invalide")
                        || lower.contains("payload invalide");
        }

        // =====================================================================================
        // CLASSIFICATION DES ERREURS MÉTIER (règles de gestion)
        // =====================================================================================

        /** Résultat de la classification d'une erreur métier. */
        private record BusinessErrorInfo(HttpStatus status, String title, String message) {}

        /**
         * Classe une erreur MÉTIER à partir du message brut.
         * <p>Ne concerne QUE les règles de gestion (facture vide, non certifiée, déjà
         * certifiée, annulée, exercice clos, données de facture invalides…) —
         * pas les licences, pas le MCF, pas les erreurs techniques.</p>
         *
         * @return une {@link BusinessErrorInfo}, ou {@code null} si le message ne correspond
         *         à aucune règle métier connue.
         */
        private BusinessErrorInfo classifyBusinessError(String rawMessage) {
                if (rawMessage == null || rawMessage.isBlank()) return null;
                String lower = rawMessage.toLowerCase();

                // ─────────────────────────────────────────────────────────────────────────────
                // 1. Facture vide / sans ligne → 400 BAD REQUEST
                // ─────────────────────────────────────────────────────────────────────────────
                if (lower.contains("au moins une ligne")
                        || lower.contains("doit contenir au moins une ligne")
                        || lower.contains("facture vide")
                        || lower.contains("aucune ligne")
                        || lower.contains("sans ligne")) {
                        return new BusinessErrorInfo(
                                HttpStatus.BAD_REQUEST,
                                "Facture vide",
                                "Une facture doit contenir au moins une ligne d'article. "
                                        + "Veuillez ajouter au moins une ligne avant de valider.");
                }

                // ─────────────────────────────────────────────────────────────────────────────
                // 2. Facture non imprimable (ni certifiée ni duplicata) → 422
                // ─────────────────────────────────────────────────────────────────────────────
                if (lower.contains("ni certifiée ni un duplicata")
                        || lower.contains("impression refusée")
                        || lower.contains("facture non certifiée")
                        || lower.contains("n'est pas certifiée")) {
                        return new BusinessErrorInfo(
                                HttpStatus.UNPROCESSABLE_ENTITY,
                                "Facture non imprimable",
                                "Cette facture ne peut pas être imprimée car elle n'est ni certifiée ni un duplicata. "
                                        + "Veuillez d'abord la certifier auprès du MCF.");
                }

                // ─────────────────────────────────────────────────────────────────────────────
                // 3. Facture déjà certifiée → 409
                // ─────────────────────────────────────────────────────────────────────────────
                if (lower.contains("facture déjà certifiée")
                        || lower.contains("invoice already certified")) {
                        return new BusinessErrorInfo(
                                HttpStatus.CONFLICT,
                                "Facture déjà certifiée",
                                "Cette facture a déjà été certifiée. Aucune nouvelle certification n'est nécessaire.");
                }

                // ─────────────────────────────────────────────────────────────────────────────
                // 4. Facture annulée / verrouillée / supprimée → 403
                // ─────────────────────────────────────────────────────────────────────────────
                if (lower.contains("facture annulée")
                        || lower.contains("facture verrouillée")
                        || lower.contains("facture supprimée")) {
                        return new BusinessErrorInfo(
                                HttpStatus.FORBIDDEN,
                                "Opération interdite",
                                rawMessage);
                }

                // ─────────────────────────────────────────────────────────────────────────────
                // 5. Exercice comptable clos → 422
                // ─────────────────────────────────────────────────────────────────────────────
                if (lower.contains("exercice clos")
                        || lower.contains("exercice comptable fermé")) {
                        return new BusinessErrorInfo(
                                HttpStatus.UNPROCESSABLE_ENTITY,
                                "Exercice comptable clos",
                                "Aucune opération n'est possible sur un exercice comptable clos.");
                }

                // ─────────────────────────────────────────────────────────────────────────────
                // 6. ⭐ Montants non calculés avant sauvegarde (callback @PrePersist) → 422
                //     Levé par InvoiceLine.validate()
                // ─────────────────────────────────────────────────────────────────────────────
                if (lower.contains("montants doivent être calculés")
                        || lower.contains("montants doivent etre calcules")
                        || lower.contains("appelez invoicecalculationservice")
                        || (lower.contains("montant") && lower.contains("calcul") && lower.contains("avant"))) {
                        return new BusinessErrorInfo(
                                HttpStatus.UNPROCESSABLE_ENTITY,
                                "Montants non calculés",
                                "Les montants de la facture doivent être calculés par InvoiceCalculationService "
                                        + "avant toute sauvegarde. Veuillez relancer le calcul des totaux puis réessayer.");
                }

                // ─────────────────────────────────────────────────────────────────────────────
                // 7. Montants / totaux incohérents → 422
                // ─────────────────────────────────────────────────────────────────────────────
                if (lower.contains("montant") && (lower.contains("négatif") || lower.contains("invalide"))) {
                        return new BusinessErrorInfo(
                                HttpStatus.UNPROCESSABLE_ENTITY,
                                "Montant invalide",
                                rawMessage);
                }
                if (lower.contains("total") && (lower.contains("incohérent") || lower.contains("différent"))) {
                        return new BusinessErrorInfo(
                                HttpStatus.UNPROCESSABLE_ENTITY,
                                "Total incohérent",
                                rawMessage);
                }

                // ─────────────────────────────────────────────────────────────────────────────
                // 8. Taux / remise / TVA invalides → 422
                // ─────────────────────────────────────────────────────────────────────────────
                if ((lower.contains("taux") || lower.contains("remise") || lower.contains("tva"))
                        && (lower.contains("invalide") || lower.contains("hors") || lower.contains("négatif"))) {
                        return new BusinessErrorInfo(
                                HttpStatus.UNPROCESSABLE_ENTITY,
                                "Valeur invalide",
                                rawMessage);
                }

                // ─────────────────────────────────────────────────────────────────────────────
                // 9. Client / tiers manquant → 422
                // ─────────────────────────────────────────────────────────────────────────────
                if (lower.contains("client") && (lower.contains("obligatoire") || lower.contains("requis") || lower.contains("manquant"))) {
                        return new BusinessErrorInfo(
                                HttpStatus.UNPROCESSABLE_ENTITY,
                                "Client manquant",
                                rawMessage);
                }

                // ─────────────────────────────────────────────────────────────────────────────
                // 10. ⭐ FALLBACK HEURISTIQUE : message qui ressemble à une règle métier
                // ─────────────────────────────────────────────────────────────────────────────
                if (looksLikeBusinessRule(lower)) {
                        return new BusinessErrorInfo(
                                HttpStatus.UNPROCESSABLE_ENTITY,
                                "Règle métier violée",
                                rawMessage);
                }

                return null;
        }

        /**
         * Détecte heuristiquement si un message (déjà en minuscules) ressemble à une règle
         * métier plutôt qu'à une erreur technique.
         */
        private boolean looksLikeBusinessRule(String lowerMsg) {
                boolean startsWithArticle =
                        lowerMsg.startsWith("la ")
                                || lowerMsg.startsWith("le ")
                                || lowerMsg.startsWith("les ")
                                || lowerMsg.startsWith("l'")
                                || lowerMsg.startsWith("un ")
                                || lowerMsg.startsWith("une ")
                                || lowerMsg.startsWith("des ")
                                || lowerMsg.startsWith("cette ")
                                || lowerMsg.startsWith("ce ")
                                || lowerMsg.startsWith("ces ");

                if (!startsWithArticle) return false;

                return lowerMsg.contains(" doit ")
                        || lowerMsg.contains(" ne peut ")
                        || lowerMsg.contains(" ne doit ")
                        || lowerMsg.contains(" impossible ")
                        || lowerMsg.contains(" interdit")
                        || lowerMsg.contains(" refusé")
                        || lowerMsg.contains(" refusée")
                        || lowerMsg.contains(" obligatoire")
                        || lowerMsg.contains(" requis")
                        || lowerMsg.contains(" requise")
                        || lowerMsg.contains(" invalide")
                        || lowerMsg.contains(" incohérent")
                        || lowerMsg.contains(" déjà ")
                        || lowerMsg.contains(" manquant")
                        || lowerMsg.contains(" manquante");
        }

        // =====================================================================================
        // HELPERS — DÉSÉRIALISATION JACKSON
        // =====================================================================================

        private String extractFieldPath(JsonMappingException jme) {
                if (jme.getPath() == null || jme.getPath().isEmpty()) {
                        return "(racine)";
                }
                return jme.getPath().stream()
                        .map(Reference::getFieldName)
                        .filter(Objects::nonNull)
                        .reduce((a, b) -> a + "." + b)
                        .orElse("(racine)");
        }

        private String buildFormatErrorMessage(String field, String value, Class<?> target) {
                if (target == null) {
                        return String.format("La valeur '%s' du champ '%s' a un format invalide.", value, field);
                }
                return switch (target.getSimpleName()) {
                        case "LocalDate" -> String.format(
                                "Le champ '%s' : la valeur '%s' n'est pas une date valide. "
                                        + "Format attendu : yyyy-MM-dd (ex: 2026-09-03).",
                                field, value);
                        case "LocalDateTime" -> String.format(
                                "Le champ '%s' : la valeur '%s' n'est pas une date-heure valide. "
                                        + "Format attendu : ISO-8601 'yyyy-MM-dd'T'HH:mm:ss' "
                                        + "(ex: 2026-09-03T00:00:00).",
                                field, value);
                        case "LocalTime" -> String.format(
                                "Le champ '%s' : la valeur '%s' n'est pas une heure valide. "
                                        + "Format attendu : HH:mm:ss (ex: 14:30:00).",
                                field, value);
                        case "Instant", "OffsetDateTime", "ZonedDateTime" -> String.format(
                                "Le champ '%s' : la valeur '%s' n'est pas un instant valide. "
                                        + "Format attendu : ISO-8601 avec fuseau (ex: 2026-09-03T00:00:00Z).",
                                field, value);
                        case "UUID" -> String.format(
                                "Le champ '%s' : la valeur '%s' n'est pas un UUID valide.", field, value);
                        case "Integer", "Long", "Short", "Byte", "BigInteger" -> String.format(
                                "Le champ '%s' : la valeur '%s' n'est pas un nombre entier valide.", field, value);
                        case "Double", "Float", "BigDecimal" -> String.format(
                                "Le champ '%s' : la valeur '%s' n'est pas un nombre décimal valide.", field, value);
                        case "Boolean" -> String.format(
                                "Le champ '%s' : la valeur '%s' n'est pas un booléen valide (true/false).",
                                field, value);
                        default -> String.format(
                                "Le champ '%s' : la valeur '%s' n'est pas convertible en %s.",
                                field, value, target.getSimpleName());
                };
        }

        // =====================================================================================
        // 1. ERREURS DE CONTRAINTE DE DONNÉES
        // =====================================================================================

        @ExceptionHandler(DataIntegrityViolationException.class)
        public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(
                DataIntegrityViolationException ex, HttpServletRequest request) {

                Throwable rootCause = ex.getRootCause();
                String message;

                if (rootCause instanceof org.hibernate.exception.ConstraintViolationException cve) {
                        String constraintName = cve.getConstraintName();
                        String detail = cve.getSQLException().getMessage();
                        String field = extraireChamp(detail);
                        String valeur = extraireValeur(detail);

                        if (field != null) {
                                message = String.format("La valeur '%s' existe déjà pour le champ '%s' (contrainte: %s)",
                                        valeur != null ? valeur : "?", field, constraintName);
                        } else {
                                message = String.format("Violation de la contrainte '%s' : %s", constraintName, detail);
                        }
                        log.warn("Conflit de données : {}", message);
                } else {
                        log.warn("Violation d'intégrité : {}", ex.getMessage());
                        message = "Impossible de traiter la requête : une contrainte d'intégrité a été violée";
                }

                return buildError(HttpStatus.CONFLICT, "Conflit de données", message, request);
        }

        private String extraireChamp(String detail) {
                if (detail == null) return null;
                int start = detail.indexOf("Key (");
                if (start == -1) return null;
                int endField = detail.indexOf(")=", start);
                if (endField == -1) return null;
                return detail.substring(start + 5, endField);
        }

        private String extraireValeur(String detail) {
                if (detail == null) return null;
                int startVal = detail.indexOf(")=(");
                if (startVal == -1) return null;
                int endVal = detail.indexOf(")", startVal + 3);
                if (endVal == -1) return null;
                return detail.substring(startVal + 3, endVal);
        }

        // =====================================================================================
        // 2. EXCEPTIONS DE VERROUILLAGE
        // =====================================================================================

        @ExceptionHandler({
                ObjectOptimisticLockingFailureException.class,
                OptimisticLockingFailureException.class,
                OptimisticLockException.class
        })
        public ResponseEntity<ErrorResponse> handleOptimisticLocking(Exception ex, HttpServletRequest request) {
                log.warn("Conflit de verrouillage optimiste : {}", ex.getMessage());
                return buildError(HttpStatus.CONFLICT, "Conflit de concurrence",
                        "La ressource a été modifiée entre-temps par un autre utilisateur. " +
                                "Veuillez recharger les données et réessayer.", request);
        }

        @ExceptionHandler({
                PessimisticLockingFailureException.class,
                PessimisticLockException.class
        })
        public ResponseEntity<ErrorResponse> handlePessimisticLocking(Exception ex, HttpServletRequest request) {
                log.warn("Conflit de verrouillage pessimiste : {}", ex.getMessage());
                return buildError(HttpStatus.CONFLICT, "Ressource verrouillée",
                        "La ressource est actuellement verrouillée par une autre opération. " +
                                "Veuillez réessayer dans quelques instants.", request);
        }

        // =====================================================================================
        // 3. EXCEPTIONS JPA / TRANSACTION
        // =====================================================================================

        @ExceptionHandler(JpaObjectRetrievalFailureException.class)
        public ResponseEntity<ErrorResponse> handleJpaObjectRetrieval(JpaObjectRetrievalFailureException ex, HttpServletRequest request) {
                log.warn("Entité JPA introuvable : {}", ex.getMessage());
                return buildError(HttpStatus.NOT_FOUND, "Ressource introuvable",
                        "L'entité demandée n'existe pas ou a été supprimée.", request);
        }

        @ExceptionHandler(JpaSystemException.class)
        public ResponseEntity<ErrorResponse> handleJpaSystemException(JpaSystemException ex, HttpServletRequest request) {
                log.error("Erreur système JPA : {}", ex.getMessage(), ex);
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur de persistance",
                        "Une erreur est survenue lors de l'accès à la base de données.", request);
        }

        @ExceptionHandler(TransactionSystemException.class)
        public ResponseEntity<ErrorResponse> handleTransactionSystemException(TransactionSystemException ex, HttpServletRequest request) {
                log.error("Erreur du système transactionnel : {}", ex.getMessage(), ex);
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur transactionnelle",
                        "La transaction n'a pas pu être finalisée correctement.", request);
        }

        @ExceptionHandler(UnexpectedRollbackException.class)
        public ResponseEntity<ErrorResponse> handleUnexpectedRollback(UnexpectedRollbackException ex, HttpServletRequest request) {
                log.error("Rollback inattendu de transaction : {}", ex.getMessage(), ex);
                return buildError(HttpStatus.CONFLICT, "Transaction annulée",
                        "L'opération a été annulée suite à une erreur interne. Aucune modification n'a été enregistrée.", request);
        }

        // =====================================================================================
        // 4. EXCEPTIONS JACKSON / JSON
        // =====================================================================================

        @ExceptionHandler(JsonMappingException.class)
        public ResponseEntity<ErrorResponse> handleJsonMapping(JsonMappingException ex, HttpServletRequest request) {
                log.error("Erreur de mapping JSON : {}", ex.getMessage(), ex);
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur de sérialisation",
                        "La structure des données n'a pas pu être convertie en JSON.", request);
        }

        @ExceptionHandler(JsonProcessingException.class)
        public ResponseEntity<ErrorResponse> handleJsonProcessing(JsonProcessingException ex, HttpServletRequest request) {
                log.error("Erreur de traitement JSON : {}", ex.getMessage(), ex);
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur JSON",
                        "Une erreur est survenue lors du traitement des données JSON.", request);
        }

        @ExceptionHandler(HttpMessageNotWritableException.class)
        public ResponseEntity<ErrorResponse> handleHttpMessageNotWritable(HttpMessageNotWritableException ex, HttpServletRequest request) {
                log.error("Impossible d'écrire la réponse : {}", ex.getMessage(), ex);
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur de réponse",
                        "La réponse n'a pas pu être sérialisée correctement.", request);
        }

        // =====================================================================================
        // 5. EXCEPTIONS DE VALIDATION
        // =====================================================================================

        @ExceptionHandler(ValidationException.class)
        public ResponseEntity<ErrorResponse> handleValidationException(ValidationException ex, HttpServletRequest request) {
                log.warn("Erreur de validation : {}", ex.getMessage());
                return buildError(HttpStatus.BAD_REQUEST, "Erreur de validation",
                        ex.getMessage() != null ? ex.getMessage() : "Les données ne respectent pas les règles de validation.", request);
        }

        // =====================================================================================
        // 6. SPRING MVC / RESSOURCES
        // =====================================================================================

        @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
        public ResponseEntity<ErrorResponse> handleMediaTypeNotAcceptable(HttpMediaTypeNotAcceptableException ex, HttpServletRequest request) {
                log.warn("Type de média non acceptable : {}", ex.getMessage());
                return buildError(HttpStatus.NOT_ACCEPTABLE, "Type de média non acceptable",
                        "Le type de média demandé n'est pas supporté par le serveur.", request);
        }

        // =====================================================================================
        // 7. AUTHENTIFICATION SPRING SECURITY
        // =====================================================================================

        @ExceptionHandler(AuthenticationCredentialsNotFoundException.class)
        public ResponseEntity<ErrorResponse> handleAuthCredentialsNotFound(AuthenticationCredentialsNotFoundException ex, HttpServletRequest request) {
                log.warn("Aucun identifiant d'authentification trouvé : {}", ex.getMessage());
                return buildError(HttpStatus.UNAUTHORIZED, "Authentification requise",
                        "Aucun identifiant d'authentification n'a été fourni.", request);
        }

        @ExceptionHandler(DisabledException.class)
        public ResponseEntity<ErrorResponse> handleDisabled(DisabledException ex, HttpServletRequest request) {
                log.warn("Compte désactivé : {}", ex.getMessage());
                return buildError(HttpStatus.FORBIDDEN, "Compte désactivé",
                        "Votre compte est désactivé. Contactez un administrateur.", request);
        }

        @ExceptionHandler(LockedException.class)
        public ResponseEntity<ErrorResponse> handleLocked(LockedException ex, HttpServletRequest request) {
                log.warn("Compte verrouillé : {}", ex.getMessage());
                return buildError(HttpStatus.FORBIDDEN, "Compte verrouillé",
                        "Votre compte est verrouillé. Contactez un administrateur.", request);
        }

        @ExceptionHandler(AccountExpiredException.class)
        public ResponseEntity<ErrorResponse> handleAccountExpired(AccountExpiredException ex, HttpServletRequest request) {
                log.warn("Compte expiré : {}", ex.getMessage());
                return buildError(HttpStatus.FORBIDDEN, "Compte expiré",
                        "Votre compte a expiré. Contactez un administrateur.", request);
        }

        @ExceptionHandler(CredentialsExpiredException.class)
        public ResponseEntity<ErrorResponse> handleCredentialsExpired(CredentialsExpiredException ex, HttpServletRequest request) {
                log.warn("Identifiants expirés : {}", ex.getMessage());
                return buildError(HttpStatus.FORBIDDEN, "Identifiants expirés",
                        "Vos identifiants ont expiré. Veuillez les renouveler.", request);
        }

        // =====================================================================================
        // 8. UPLOAD / MULTIPART
        // =====================================================================================

        @ExceptionHandler(MultipartException.class)
        public ResponseEntity<ErrorResponse> handleMultipartException(MultipartException ex, HttpServletRequest request) {
                log.warn("Erreur de traitement multipart : {}", ex.getMessage());
                return buildError(HttpStatus.BAD_REQUEST, "Erreur d'upload",
                        "Le fichier ou le formulaire envoyé est invalide.", request);
        }

        // =====================================================================================
        // 9. DIVERS
        // =====================================================================================

        @ExceptionHandler(TimeoutException.class)
        public ResponseEntity<ErrorResponse> handleTimeoutException(TimeoutException ex, HttpServletRequest request) {
                log.warn("Délai d'attente dépassé : {}", ex.getMessage());
                return buildError(HttpStatus.REQUEST_TIMEOUT, "Délai dépassé",
                        "L'opération a pris trop de temps. Veuillez réessayer.", request);
        }

        @ExceptionHandler(UnsupportedOperationException.class)
        public ResponseEntity<ErrorResponse> handleUnsupportedOperation(UnsupportedOperationException ex, HttpServletRequest request) {
                log.warn("Opération non supportée : {}", ex.getMessage());
                return buildError(HttpStatus.NOT_IMPLEMENTED, "Opération non supportée",
                        "Cette opération n'est pas encore disponible.", request);
        }

        @ExceptionHandler(ArithmeticException.class)
        public ResponseEntity<ErrorResponse> handleArithmetic(ArithmeticException ex, HttpServletRequest request) {
                log.warn("Erreur arithmétique : {}", ex.getMessage());
                return buildError(HttpStatus.BAD_REQUEST, "Erreur de calcul",
                        "Une erreur mathématique s'est produite : " + ex.getMessage(), request);
        }

        // =====================================================================================
        // 10. DÉTECTION MCF (par nom de classe — aucun import jSerialComm)
        // =====================================================================================

        /** Pattern d'une réponse MCF signalant un échec de commande : "C0h échoué : ..." */
        private static final Pattern MCF_CMD_FAILURE_PATTERN =
                Pattern.compile("C[0-9A-Fa-f]+h\\s+échoué\\s*:");

        /** Résultat de la classification d'une erreur métier renvoyée par le MCF. */
        private record McfBusinessErrorInfo(HttpStatus status, String title, String message) {}

        /**
         * Détecte une erreur MÉTIER du MCF (le MCF est joignable, mais rejette la commande).
         * <p>
         * Exemples de messages reconnus :
         * <ul>
         *   <li>{@code C0h échoué : E:Invoice number cannot be duplicated!}</li>
         *   <li>{@code Échec de la communication avec le MCF : C0h échoué : E:...}</li>
         * </ul>
         * ⚠️ Ce test doit être effectué AVANT {@link #isMcfCommunicationFailure(Throwable)},
         * car le service MCF préfixe ces réponses par « Échec de la communication avec le MCF ».
         */
        private boolean isMcfBusinessError(String message) {
                return message != null && MCF_CMD_FAILURE_PATTERN.matcher(message).find();
        }

        /**
         * Classe une erreur métier MCF à partir du détail renvoyé après {@code E:} ou {@code W:}.
         *
         * @return une {@link McfBusinessErrorInfo} (jamais {@code null}).
         */
        private McfBusinessErrorInfo classifyMcfBusinessError(String rawMessage) {
                String detail = rawMessage;

                int idx = rawMessage.indexOf("E:");
                if (idx < 0) idx = rawMessage.indexOf("W:");
                if (idx >= 0 && idx + 2 < rawMessage.length()) {
                        detail = rawMessage.substring(idx + 2).trim();
                }

                String lower = detail.toLowerCase();

                // --- 409 CONFLICT : numéro de facture déjà certifié ---
                if (lower.contains("invoice number cannot be duplicated")
                        || lower.contains("invoice number already exists")
                        || lower.contains("duplicated invoice")
                        || (lower.contains("numéro de facture") && lower.contains("dupliqu"))) {
                        return new McfBusinessErrorInfo(
                                HttpStatus.CONFLICT,
                                "Numéro de facture en doublon",
                                "Ce numéro de facture a déjà été certifié par le MCF. "
                                        + "Chaque facture doit posséder un numéro unique. "
                                        + "Veuillez corriger le numéro et relancer la certification.");
                }

                // --- 404 NOT_FOUND : facture inconnue du MCF ---
                if (lower.contains("invoice not found")
                        || lower.contains("facture introuvable")) {
                        return new McfBusinessErrorInfo(
                                HttpStatus.NOT_FOUND,
                                "Facture introuvable",
                                "La facture référencée n'existe pas dans le MCF.");
                }

                // --- 422 UNPROCESSABLE_ENTITY : signature / sceau invalide ---
                if (lower.contains("invalid signature")
                        || lower.contains("signature invalide")
                        || lower.contains("seal invalid")
                        || lower.contains("sceau invalide")) {
                        return new McfBusinessErrorInfo(
                                HttpStatus.UNPROCESSABLE_ENTITY,
                                "Signature invalide",
                                "La signature ou le sceau de la facture n'a pas été accepté par le MCF.");
                }

                // --- 422 UNPROCESSABLE_ENTITY : données de facture invalides ---
                if (lower.contains("invalid invoice")
                        || lower.contains("invalid data")
                        || lower.contains("données invalides")) {
                        return new McfBusinessErrorInfo(
                                HttpStatus.UNPROCESSABLE_ENTITY,
                                "Données de facture invalides",
                                detail);
                }

                // --- Défaut : 422 — le MCF a compris la commande mais la refuse ---
                return new McfBusinessErrorInfo(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "Erreur de certification MCF",
                        detail.isBlank() ? rawMessage : detail);
        }

        /**
         * Détecte une vraie panne de communication avec le MCF (port série, timeout, matériel absent).
         */
        private boolean isMcfCommunicationFailure(Throwable ex) {
                Throwable current = ex;
                while (current != null) {
                        String className = current.getClass().getName();
                        if (className.startsWith("com.fazecast.jSerialComm.SerialPort")) {
                                return true;
                        }
                        String message = current.getMessage();
                        if (message != null) {
                                if (isMcfBusinessError(message)) {
                                        return false;
                                }
                                String lower = message.toLowerCase();
                                if (lower.contains("échec de la communication avec le mcf")
                                        || lower.contains("mcf non joignable")
                                        || lower.contains("mcf injoignable")
                                        || lower.contains("mcf inaccessible")
                                        || lower.contains("serial port")
                                        || lower.contains("serialport")
                                        || lower.contains("port descriptor")
                                        || lower.contains("timeout")
                                        || lower.contains("timed out")) {
                                        return true;
                                }
                        }
                        current = current.getCause();
                }
                return false;
        }

        // =====================================================================================
        // 11. EXCEPTIONS EXISTANTES
        // =====================================================================================

        @ExceptionHandler(NumberFormatException.class)
        public ResponseEntity<ErrorResponse> handleNumberFormatException(NumberFormatException ex, HttpServletRequest request) {
                log.warn("Conversion de nombre échouée : {}", ex.getMessage());
                return buildError(HttpStatus.BAD_REQUEST, "Paramètre invalide",
                        "Format de nombre incorrect : " + ex.getMessage(), request);
        }

        @ExceptionHandler(NullPointerException.class)
        public ResponseEntity<ErrorResponse> handleNullPointerException(NullPointerException ex, HttpServletRequest request) {
                log.error("NullPointerException survenue : {}", ex.getMessage(), ex);
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur interne",
                        "Une valeur nulle inattendue a été rencontrée", request);
        }

        @ExceptionHandler(ResourceAccessException.class)
        public ResponseEntity<ErrorResponse> handleResourceAccessException(ResourceAccessException ex, HttpServletRequest request) {
                if (ex.getCause() instanceof InterruptedException) {
                        log.warn("Requête externe interrompue (timeout) : {}", ex.getMessage());
                        return buildError(HttpStatus.REQUEST_TIMEOUT, "Délai d'attente dépassé",
                                "Le service externe a mis trop de temps à répondre. Veuillez réessayer.", request);
                }
                log.error("Erreur d'accès à une ressource externe : {}", ex.getMessage(), ex);
                return buildError(HttpStatus.BAD_GATEWAY, "Erreur de communication",
                        "Impossible de contacter le service externe. Veuillez réessayer plus tard.", request);
        }

        @ExceptionHandler(MailException.class)
        public ResponseEntity<ErrorResponse> handleMailException(MailException ex, HttpServletRequest request) {
                log.error("Erreur d'envoi d'email : {}", ex.getMessage());
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur lors de l'envoi de l'email", ex.getMessage(), request);
        }

        @ExceptionHandler(MessagingException.class)
        public ResponseEntity<ErrorResponse> handleMessagingException(MessagingException ex, HttpServletRequest request) {
                log.error("Erreur de composition du message email : {}", ex.getMessage());
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur de composition du message", ex.getMessage(), request);
        }

        /**
         * Requête invalide (argument, format, base64...).
         */
        @ExceptionHandler(IllegalArgumentException.class)
        public ResponseEntity<ErrorResponse> handleIllegalArgumentException(IllegalArgumentException ex, HttpServletRequest request) {
                String msg = ex.getMessage();

                // 1. Licence
                if (isLicenseRelated(msg)) {
                        LicenseErrorInfo info = classifyLicenseError(msg);
                        log.warn("Erreur de licence (IllegalArgumentException) : {} → {}", msg, info.status());
                        return buildError(info.status(), info.title(), info.message(), request);
                }

                // 2. Règle métier
                BusinessErrorInfo businessInfo = classifyBusinessError(msg);
                if (businessInfo != null) {
                        log.warn("Règle métier violée (IllegalArgumentException) : {} → {}", msg, businessInfo.status());
                        return buildError(businessInfo.status(), businessInfo.title(), businessInfo.message(), request);
                }

                // 3. Défaut
                log.warn("Requête invalide : {}", msg);
                return buildError(HttpStatus.BAD_REQUEST, "Paramètre invalide", msg, request);
        }

        @ExceptionHandler(MethodArgumentNotValidException.class)
        public ResponseEntity<ValidationErrorResponse> handleValidationExceptions(MethodArgumentNotValidException ex, HttpServletRequest request) {
                Map<String, String> errors = new HashMap<>();
                ex.getBindingResult().getFieldErrors().forEach(e -> errors.put(e.getField(), e.getDefaultMessage()));
                log.warn("Erreur de validation : {}", errors);
                return buildValidationError(HttpStatus.BAD_REQUEST, "Erreur de validation", "Les données fournies sont invalides", request, errors);
        }

        @ExceptionHandler(ConstraintViolationException.class)
        public ResponseEntity<ValidationErrorResponse> handleConstraintViolationException(ConstraintViolationException ex, HttpServletRequest request) {
                Map<String, String> errors = new HashMap<>();
                ex.getConstraintViolations().forEach(v -> errors.put(v.getPropertyPath().toString(), v.getMessage()));
                log.warn("Violation de contrainte : {}", errors);
                return buildValidationError(HttpStatus.BAD_REQUEST, "Erreur de validation", "Violation de contraintes", request, errors);
        }

        @ExceptionHandler(MissingServletRequestParameterException.class)
        public ResponseEntity<ErrorResponse> handleMissingParams(MissingServletRequestParameterException ex, HttpServletRequest request) {
                log.warn("Paramètre manquant : {}", ex.getMessage());
                return buildError(HttpStatus.BAD_REQUEST, "Paramètre manquant", ex.getMessage(), request);
        }

        @ExceptionHandler(MethodArgumentTypeMismatchException.class)
        public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
                log.warn("Type de paramètre incorrect : {}", ex.getMessage());
                String message = String.format("Le paramètre '%s' doit être de type %s", ex.getName(), ex.getRequiredType().getSimpleName());
                return buildError(HttpStatus.BAD_REQUEST, "Type de paramètre invalide", message, request);
        }

        /**
         * Erreur de désérialisation du corps de requête.
         */
        @ExceptionHandler(HttpMessageNotReadableException.class)
        public ResponseEntity<ValidationErrorResponse> handleHttpMessageNotReadable(
                HttpMessageNotReadableException ex, HttpServletRequest request) {

                Throwable cause = ex.getCause();
                Map<String, String> fieldErrors = new HashMap<>();

                // 1) Format d'un champ précis
                if (cause instanceof InvalidFormatException ife) {
                        String field = extractFieldPath(ife);
                        String value = String.valueOf(ife.getValue());
                        Class<?> target = ife.getTargetType();

                        String detail = buildFormatErrorMessage(field, value, target);
                        fieldErrors.put(field, detail);

                        log.warn("Corps de requête illisible — champ '{}' = '{}' (cible : {})",
                                field, value, target != null ? target.getSimpleName() : "?");

                        return buildValidationError(HttpStatus.BAD_REQUEST,
                                "Format de données invalide",
                                "Un ou plusieurs champs ont un format incorrect.",
                                request, fieldErrors);
                }

                // 2) Type incompatible sans erreur de format
                if (cause instanceof MismatchedInputException mie) {
                        String field = extractFieldPath(mie);
                        Class<?> target = mie.getTargetType();

                        String detail = String.format(
                                "Le champ '%s' doit être de type %s.",
                                field, target != null ? target.getSimpleName() : "attendu");
                        fieldErrors.put(field, detail);

                        log.warn("Type incompatible — {}", detail);

                        return buildValidationError(HttpStatus.BAD_REQUEST,
                                "Type de données invalide",
                                "Un ou plusieurs champs ont un type incorrect.",
                                request, fieldErrors);
                }

                // 3) JSON syntaxiquement malformé
                if (cause instanceof JsonParseException jpe) {
                        String detail = jpe.getOriginalMessage();
                        fieldErrors.put("(corps)", detail);

                        log.warn("JSON malformé : {}", detail);

                        return buildValidationError(HttpStatus.BAD_REQUEST,
                                "JSON malformé",
                                "Le corps de la requête n'est pas un JSON valide.",
                                request, fieldErrors);
                }

                // 4) Fallback
                String raw = ex.getMostSpecificCause().getMessage();
                fieldErrors.put("(corps)", raw);

                log.warn("Corps de requête illisible : {}", raw);

                return buildValidationError(HttpStatus.BAD_REQUEST,
                        "Corps de requête invalide",
                        "Le corps de la requête n'a pas pu être interprété.",
                        request, fieldErrors);
        }

        @ExceptionHandler(AccessDeniedException.class)
        public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
                log.warn("Accès refusé : {}", ex.getMessage());
                return buildError(HttpStatus.FORBIDDEN, "Accès refusé", "Vous n'avez pas les droits nécessaires", request);
        }

        @ExceptionHandler(AuthenticationException.class)
        public ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
                log.warn("Authentification échouée : {}", ex.getMessage());
                return buildError(HttpStatus.UNAUTHORIZED, "Non authentifié", "Vous devez être authentifié", request);
        }

        // =====================================================================================
        // ⭐ 12. GESTION DES ERREURS D'ACCÈS AUX DONNÉES (AVEC DÉTECTION MÉTIER ENCAPSULÉE)
        // =====================================================================================

        /**
         * Handler spécifique pour {@link InvalidDataAccessApiUsageException}.
         * <p>
         * Cette exception est levée par Spring/Hibernate lorsqu'une opération JPA est
         * utilisée de manière incorrecte — c'est notamment le cas quand un callback
         * {@code @PrePersist} / {@code @PreUpdate} (ex: {@code InvoiceLine.validate()})
         * lance une {@link IllegalStateException} ou une {@link IllegalArgumentException}.
         * <p>
         * On délègue à {@link #handleDataAccessException(DataAccessException, HttpServletRequest)}
         * pour appliquer la même logique de classification métier.
         */
        @ExceptionHandler(InvalidDataAccessApiUsageException.class)
        public ResponseEntity<ErrorResponse> handleInvalidDataAccessApiUsage(
                InvalidDataAccessApiUsageException ex, HttpServletRequest request) {
                return handleDataAccessException(ex, request);
        }

        /**
         * Gestion unifiée des erreurs d'accès aux données.
         * <p>
         * ⭐ Point crucial : Spring/Hibernate encapsule souvent une règle MÉTIER dans une
         * {@link DataAccessException} (ex: {@code InvalidDataAccessApiUsageException} →
         * {@code IllegalStateException} levée par un {@code @PrePersist}).
         * <p>
         * On inspecte donc la <b>cause racine</b> pour :
         * <ol>
         *   <li>Détecter les erreurs de LICENCE → statut HTTP adapté.</li>
         *   <li>Détecter les règles MÉTIER (montants non calculés, facture vide, etc.)
         *       → 4xx adapté au lieu d'un 500 opaque.</li>
         *   <li>Sinon → vrai 500 (erreur technique d'accès aux données).</li>
         * </ol>
         */
        @ExceptionHandler(DataAccessException.class)
        public ResponseEntity<ErrorResponse> handleDataAccessException(DataAccessException ex, HttpServletRequest request) {

                // 1) Récupérer la cause racine la plus spécifique
                Throwable root = ex.getMostSpecificCause();
                String rootMsg = (root != null) ? root.getMessage() : null;

                // 2) Cause racine de type métier : IllegalStateException / IllegalArgumentException
                if (root instanceof IllegalStateException || root instanceof IllegalArgumentException) {

                        // 2.a) Erreur de licence encapsulée
                        if (isLicenseRelated(rootMsg)) {
                                LicenseErrorInfo info = classifyLicenseError(rootMsg);
                                log.warn("Licence encapsulée dans DataAccessException : {} → {}",
                                        rootMsg, info.status());
                                return buildError(info.status(), info.title(), info.message(), request);
                        }

                        // 2.b) Règle métier encapsulée (ex: montants non calculés)
                        BusinessErrorInfo businessInfo = classifyBusinessError(rootMsg);
                        if (businessInfo != null) {
                                log.warn("Règle métier encapsulée dans DataAccessException : {} → {}",
                                        rootMsg, businessInfo.status());
                                return buildError(businessInfo.status(), businessInfo.title(),
                                        businessInfo.message(), request);
                        }
                }

                // 2.c) Tenter la classification métier sur le message brut (au cas où
                //      la cause racine n'est pas une IllegalStateException/IllegalArgumentException)
                BusinessErrorInfo businessInfo = classifyBusinessError(ex.getMessage());
                if (businessInfo != null) {
                        log.warn("Règle métier détectée dans DataAccessException : {} → {}",
                                ex.getMessage(), businessInfo.status());
                        return buildError(businessInfo.status(), businessInfo.title(),
                                businessInfo.message(), request);
                }

                // 3) Fallback : vraie erreur technique d'accès aux données
                log.error("Erreur d'accès aux données : {}", ex.getMessage(), ex);
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur base de données",
                        "Une erreur est survenue lors de l'accès aux données", request);
        }

        /**
         * IllegalStateException :
         * <ol>
         *   <li>Licence → classification dédiée.</li>
         *   <li>Règle métier connue → 4xx adapté.</li>
         *   <li>Sinon → 500.</li>
         * </ol>
         */
        @ExceptionHandler(IllegalStateException.class)
        public ResponseEntity<ErrorResponse> handleIllegalStateException(IllegalStateException ex, HttpServletRequest request) {
                String msg = ex.getMessage();

                // 1. Licence
                if (isLicenseRelated(msg)) {
                        LicenseErrorInfo info = classifyLicenseError(msg);
                        log.warn("Erreur de licence (IllegalStateException) : {} → {}", msg, info.status());
                        return buildError(info.status(), info.title(), info.message(), request);
                }

                // 2. Règle métier
                BusinessErrorInfo businessInfo = classifyBusinessError(msg);
                if (businessInfo != null) {
                        log.warn("Règle métier violée (IllegalStateException) : {} → {}", msg, businessInfo.status());
                        return buildError(businessInfo.status(), businessInfo.title(), businessInfo.message(), request);
                }

                // 3. Vrai état incohérent du serveur
                log.error("État illégal : {}", msg, ex);
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur de configuration", msg, request);
        }

        /**
         * SecurityException : signature de licence invalide / clé non reconnue.
         */
        @ExceptionHandler(SecurityException.class)
        public ResponseEntity<ErrorResponse> handleSecurityException(SecurityException ex, HttpServletRequest request) {
                String msg = ex.getMessage();
                LicenseErrorInfo info = classifyLicenseError(msg);
                log.warn("Sécurité (licence) : {} → {}", msg, info.status());
                return buildError(info.status(), info.title(), info.message(), request);
        }

        @ExceptionHandler(ResponseStatusException.class)
        public ResponseEntity<ErrorResponse> handleResponseStatusException(ResponseStatusException ex, HttpServletRequest request) {
                log.warn("Response status exception: {} - {}", ex.getStatusCode(), ex.getReason(), ex);
                ErrorResponse body = new ErrorResponse(ex.getStatusCode().value(), ex.getStatusCode().toString(),
                        ex.getReason() != null ? ex.getReason() : "No reason provided", request.getMethod() + " " + request.getRequestURI());
                return new ResponseEntity<>(body, ex.getStatusCode());
        }

        /**
         * Filet de sécurité RuntimeException.
         */
        @ExceptionHandler(RuntimeException.class)
        public ResponseEntity<ErrorResponse> handleRuntimeException(RuntimeException ex, HttpServletRequest request) {
                String msg = ex.getMessage();

                // Cas 1 : licence
                if (isLicenseRelated(msg)) {
                        LicenseErrorInfo info = classifyLicenseError(msg);
                        log.warn("RuntimeException licence : {} → {}", msg, info.status());
                        return buildError(info.status(), info.title(), info.message(), request);
                }

                // Cas 2 : règle métier
                BusinessErrorInfo businessInfo = classifyBusinessError(msg);
                if (businessInfo != null) {
                        log.warn("RuntimeException métier : {} → {}", msg, businessInfo.status());
                        return buildError(businessInfo.status(), businessInfo.title(), businessInfo.message(), request);
                }

                // Cas 3 : erreur MÉTIER MCF
                if (isMcfBusinessError(msg)) {
                        McfBusinessErrorInfo info = classifyMcfBusinessError(msg);
                        log.warn("Erreur métier MCF : {} → {}", msg, info.status());
                        return buildError(info.status(), info.title(), info.message(), request);
                }

                // Cas 4 : MCF injoignable
                if (isMcfCommunicationFailure(ex)) {
                        log.warn("MCF injoignable : {}", msg);
                        return buildError(HttpStatus.SERVICE_UNAVAILABLE, "MCF indisponible",
                                "La Machine de Certification Fiscale (MCF) est injoignable. "
                                        + "Vérifiez la configuration du port série/réseau et que le matériel est connecté. "
                                        + "Détail : " + msg,
                                request);
                }

                // Cas 5 : serveur
                log.error("Erreur inattendue (RuntimeException) : {}", msg, ex);
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur interne du serveur", msg, request);
        }

        @ExceptionHandler(NoSuchElementException.class)
        public ResponseEntity<ErrorResponse> handleNoSuchElement(NoSuchElementException ex, HttpServletRequest request) {
                log.warn("Élément non trouvé : {}", ex.getMessage());
                return buildError(HttpStatus.NOT_FOUND, "Ressource non trouvée", ex.getMessage(), request);
        }

        @ExceptionHandler(BadCredentialsException.class)
        public ResponseEntity<ErrorResponse> handleBadCredentials(BadCredentialsException ex, HttpServletRequest request) {
                log.warn("Tentative de connexion échouée : {}", ex.getMessage());
                return buildError(HttpStatus.UNAUTHORIZED, "Échec d'authentification", ex.getMessage(), request);
        }

        @ExceptionHandler(EntityNotFoundException.class)
        public ResponseEntity<ErrorResponse> handleEntityNotFound(EntityNotFoundException ex, HttpServletRequest request) {
                log.warn("Entité non trouvée : {}", ex.getMessage());
                return buildError(HttpStatus.NOT_FOUND, "Ressource introuvable", ex.getMessage(), request);
        }

        @ExceptionHandler(Exception.class)
        public ResponseEntity<ErrorResponse> handleGenericException(Exception ex, HttpServletRequest request) {
                log.error("Exception non gérée : {}", ex.getMessage(), ex);
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur interne du serveur", "Une erreur inattendue s'est produite", request);
        }

        @ExceptionHandler(MissingServletRequestPartException.class)
        public ResponseEntity<ErrorResponse> handleMissingServletRequestPart(MissingServletRequestPartException ex, HttpServletRequest request) {
                log.warn("Partie de fichier manquante : {}", ex.getMessage());
                return buildError(HttpStatus.BAD_REQUEST, "Partie de fichier manquante", ex.getMessage(), request);
        }

        @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
        public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
                log.warn("Méthode HTTP non supportée : {} pour {}", ex.getMethod(), request.getRequestURI());
                String message = String.format("La méthode '%s' n'est pas supportée. Méthodes autorisées : %s",
                        ex.getMethod(), ex.getSupportedHttpMethods());
                return buildError(HttpStatus.METHOD_NOT_ALLOWED, "Méthode non autorisée", message, request);
        }

        @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
        public ResponseEntity<ErrorResponse> handleHttpMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
                log.warn("Type de média non supporté : {}", ex.getContentType());
                String message = String.format("Le type de média '%s' n'est pas supporté. Types acceptés : %s",
                        ex.getContentType(), ex.getSupportedMediaTypes());
                return buildError(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Type de média non supporté", message, request);
        }

        @ExceptionHandler(MaxUploadSizeExceededException.class)
        public ResponseEntity<ErrorResponse> handleMaxUploadSizeExceeded(
                MaxUploadSizeExceededException ex, HttpServletRequest request) {
                log.warn("Tentative d'upload d'un fichier trop volumineux : {}", ex.getMessage());
                return buildError(HttpStatus.PAYLOAD_TOO_LARGE, "Fichier trop volumineux",
                        "La taille du fichier dépasse la limite autorisée (max " + ex.getMaxUploadSize() + " octets).", request);
        }

        @ExceptionHandler(AsyncRequestTimeoutException.class)
        public ResponseEntity<ErrorResponse> handleAsyncRequestTimeout(
                AsyncRequestTimeoutException ex, HttpServletRequest request) {
                log.warn("Requête asynchrone expirée après le délai maximum autorisé.");
                return buildError(HttpStatus.SERVICE_UNAVAILABLE,
                        "Délai d'attente dépassé",
                        "La requête a pris trop de temps et a expiré. Veuillez réessayer avec un timeout plus long.",
                        request);
        }

        @ExceptionHandler(ClientAbortException.class)
        public void handleClientAbort(ClientAbortException ex, HttpServletRequest request) {
                log.warn("Connexion client interrompue (ClientAbort) : {} {}", request.getMethod(), request.getRequestURI());
        }
}
