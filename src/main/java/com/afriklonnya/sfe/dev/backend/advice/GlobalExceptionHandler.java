package com.afriklonnya.sfe.dev.backend.advice;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;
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
import java.util.concurrent.TimeoutException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

        // --- Structures de réponse ---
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

        // --- Méthodes utilitaires privées ---
        private ResponseEntity<ErrorResponse> buildError(HttpStatus status, String error, String message, HttpServletRequest request) {
                ErrorResponse body = new ErrorResponse(status.value(), error, message, request.getMethod() + " " + request.getRequestURI());
                return new ResponseEntity<>(body, status);
        }

        private ResponseEntity<ValidationErrorResponse> buildValidationError(HttpStatus status, String error, String message, HttpServletRequest request, Map<String, String> fieldErrors) {
                ValidationErrorResponse body = new ValidationErrorResponse(status.value(), error, message, request.getMethod() + " " + request.getRequestURI(), fieldErrors);
                return new ResponseEntity<>(body, status);
        }

        // =====================================================================================
        // 1. ERREURS DE CONTRAINTE DE DONNÉES
        // =====================================================================================

        @ExceptionHandler(DataIntegrityViolationException.class)
        public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(
                DataIntegrityViolationException ex, HttpServletRequest request) {

                Throwable rootCause = ex.getRootCause();
                String message = "Violation de contrainte d'intégrité des données";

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
        // 2. EXCEPTIONS DE VERROUILLAGE (OPTIMISTE / PESSIMISTE)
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
        // 4. EXCEPTIONS JACKSON / SÉRIALISATION JSON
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
        // 6. EXCEPTIONS SPRING MVC / RESSOURCES
        // =====================================================================================

        @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
        public ResponseEntity<ErrorResponse> handleMediaTypeNotAcceptable(HttpMediaTypeNotAcceptableException ex, HttpServletRequest request) {
                log.warn("Type de média non acceptable : {}", ex.getMessage());
                return buildError(HttpStatus.NOT_ACCEPTABLE, "Type de média non acceptable",
                        "Le type de média demandé n'est pas supporté par le serveur.", request);
        }

        // =====================================================================================
        // 7. EXCEPTIONS D'AUTHENTIFICATION (variantes Spring Security)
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
        // 8. EXCEPTIONS D'UPLOAD / MULTIPART
        // =====================================================================================

        @ExceptionHandler(MultipartException.class)
        public ResponseEntity<ErrorResponse> handleMultipartException(MultipartException ex, HttpServletRequest request) {
                log.warn("Erreur de traitement multipart : {}", ex.getMessage());
                return buildError(HttpStatus.BAD_REQUEST, "Erreur d'upload",
                        "Le fichier ou le formulaire envoyé est invalide.", request);
        }

        // =====================================================================================
        // 9. EXCEPTIONS DIVERSES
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
        // 10. DÉTECTION MCF (MACHINE DE CERTIFICATION FISCALE)
        //     Détection par NOM DE CLASSE — aucune dépendance compile-time sur jSerialComm.
        // =====================================================================================

        /**
         * Détecte si une exception (ou l'une de ses causes) est liée à un échec de
         * communication avec la MCF (Machine de Certification Fiscale).
         *
         * <p>La détection se fait <b>sans import</b> de jSerialComm : on inspecte le nom
         * de la classe de l'exception pour repérer toute sous-classe de
         * {@code com.fazecast.jSerialComm.SerialPortException}. Cela évite tout problème
         * de scope Maven (compile / runtime / provided) et tout cache IDE.</p>
         *
         * <p>Cas couverts :</p>
         * <ul>
         *   <li>Exceptions jSerialComm : {@code SerialPortException} et sous-classes
         *       (ex. {@code SerialPortInvalidPortException}).</li>
         *   <li>{@link RuntimeException} wrappée avec un message contenant "MCF",
         *       "serial port", "port descriptor"...</li>
         * </ul>
         */
        private boolean isMcfCommunicationFailure(Throwable ex) {
                Throwable current = ex;
                while (current != null) {
                // --- 1. Détection par nom de classe (aucun import requis) ---
                String className = current.getClass().getName();
                if (className.startsWith("com.fazecast.jSerialComm.SerialPort")) {
                        return true;
                }

                // --- 2. Détection par message (pour les RuntimeException wrappées) ---
                String message = current.getMessage();
                if (message != null) {
                        String lower = message.toLowerCase();
                        if (lower.contains("échec de la communication avec le mcf")
                                || lower.contains("mcf non joignable")
                                || lower.contains("mcf injoignable")
                                || lower.contains("mcf inaccessible")
                                || lower.contains("serial port")
                                || lower.contains("serialport")
                                || lower.contains("port descriptor")) {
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

        @ExceptionHandler(IllegalArgumentException.class)
        public ResponseEntity<ErrorResponse> handleIllegalArgumentException(IllegalArgumentException ex, HttpServletRequest request) {
                log.warn("Requête invalide : {}", ex.getMessage());
                return buildError(HttpStatus.BAD_REQUEST, "Paramètre invalide", ex.getMessage(), request);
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

        @ExceptionHandler(HttpMessageNotReadableException.class)
        public ResponseEntity<ErrorResponse> handleHttpMessageNotReadable(HttpMessageNotReadableException ex, HttpServletRequest request) {
                log.warn("Corps de requête illisible : {}", ex.getMessage());
                return buildError(HttpStatus.BAD_REQUEST, "Corps de requête invalide", "Le format du corps de la requête est incorrect", request);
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

        @ExceptionHandler(DataAccessException.class)
        public ResponseEntity<ErrorResponse> handleDataAccessException(DataAccessException ex, HttpServletRequest request) {
                log.error("Erreur d'accès aux données : {}", ex.getMessage(), ex);
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur base de données", "Une erreur est survenue lors de l'accès aux données", request);
        }

        @ExceptionHandler(IllegalStateException.class)
        public ResponseEntity<ErrorResponse> handleIllegalStateException(IllegalStateException ex, HttpServletRequest request) {
                String msg = ex.getMessage();
                if (msg != null && msg.toLowerCase().contains("licence")) {
                log.warn("Erreur métier licence : {}", msg);
                return buildError(HttpStatus.CONFLICT, "Conflit de licence", msg, request);
                }
                log.error("État illégal : {}", msg, ex);
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur de configuration", msg, request);
        }

        @ExceptionHandler(SecurityException.class)
        public ResponseEntity<ErrorResponse> handleSecurityException(SecurityException ex, HttpServletRequest request) {
                log.warn("Sécurité : {}", ex.getMessage());
                return buildError(HttpStatus.UNAUTHORIZED, "Licence corrompue", ex.getMessage(), request);
        }

        @ExceptionHandler(ResponseStatusException.class)
        public ResponseEntity<ErrorResponse> handleResponseStatusException(ResponseStatusException ex, HttpServletRequest request) {
                log.warn("Response status exception: {} - {}", ex.getStatusCode(), ex.getReason(), ex);
                ErrorResponse body = new ErrorResponse(ex.getStatusCode().value(), ex.getStatusCode().toString(),
                        ex.getReason() != null ? ex.getReason() : "No reason provided", request.getMethod() + " " + request.getRequestURI());
                return new ResponseEntity<>(body, ex.getStatusCode());
        }

        @ExceptionHandler(RuntimeException.class)
        public ResponseEntity<ErrorResponse> handleRuntimeException(RuntimeException ex, HttpServletRequest request) {
                String msg = ex.getMessage();

                // --- Cas 1 : licence invalide ---
                if (msg != null && msg.toLowerCase().contains("licence") &&
                        (msg.toLowerCase().contains("expiré") ||
                                msg.toLowerCase().contains("révoquée") ||
                                msg.toLowerCase().contains("aucune licence active"))) {
                log.warn("Licence invalide : {}", msg);
                return buildError(HttpStatus.FORBIDDEN, "Licence invalide", msg, request);
                }

                // --- Cas 2 : MCF injoignable (détection par nom de classe + message) ---
                if (isMcfCommunicationFailure(ex)) {
                log.warn("MCF injoignable : {}", msg);
                return buildError(HttpStatus.SERVICE_UNAVAILABLE, "MCF indisponible",
                        "La Machine de Certification Fiscale (MCF) est injoignable. "
                                + "Vérifiez la configuration du port série/réseau et que le matériel est connecté. "
                                + "Détail : " + msg,
                        request);
                }

                // --- Cas 3 : erreur serveur générique ---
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
