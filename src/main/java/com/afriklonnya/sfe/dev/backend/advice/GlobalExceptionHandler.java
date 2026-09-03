package com.afriklonnya.sfe.dev.backend.advice;

import lombok.extern.slf4j.Slf4j;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mail.MailException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;

import jakarta.mail.MessagingException;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import java.time.ZoneOffset;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

        // --- Structures de réponse (inchangées) ---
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

        // --- Méthodes utilitaires privées (inchangées) ---
        private ResponseEntity<ErrorResponse> buildError(HttpStatus status, String error, String message, HttpServletRequest request) {
                ErrorResponse body = new ErrorResponse(status.value(), error, message, request.getMethod() + " " + request.getRequestURI());
                return new ResponseEntity<>(body, status);
        }

        private ResponseEntity<ValidationErrorResponse> buildValidationError(HttpStatus status, String error, String message, HttpServletRequest request, Map<String, String> fieldErrors) {
                ValidationErrorResponse body = new ValidationErrorResponse(status.value(), error, message, request.getMethod() + " " + request.getRequestURI(), fieldErrors);
                return new ResponseEntity<>(body, status);
        }

        // --- Handler pour DataIntegrityViolation (unicité) ---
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

        // --- Nouveau gestionnaire pour NumberFormatException ---
        @ExceptionHandler(NumberFormatException.class)
        public ResponseEntity<ErrorResponse> handleNumberFormatException(NumberFormatException ex, HttpServletRequest request) {
                log.warn("Conversion de nombre échouée : {}", ex.getMessage());
                return buildError(HttpStatus.BAD_REQUEST, "Paramètre invalide",
                        "Format de nombre incorrect : " + ex.getMessage(), request);
        }

        // --- Nouveau gestionnaire pour NullPointerException ---
        @ExceptionHandler(NullPointerException.class)
        public ResponseEntity<ErrorResponse> handleNullPointerException(NullPointerException ex, HttpServletRequest request) {
                log.error("NullPointerException survenue – vérifiez les valeurs null dans le flux réactif : {}", ex.getMessage(), ex);
                return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur interne",
                        "Une valeur nulle inattendue a été rencontrée", request);
        }

        // --- Handler pour ResourceAccessException ---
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

        // --- Autres gestionnaires existants ---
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

        // ==================== HANDLER POUR ILLEGALSTATEEXCEPTION (LICENCE) ====================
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

        // ==================== HANDLER POUR SECURITYEXCEPTION (SIGNATURE INVALIDE) ====================
        @ExceptionHandler(SecurityException.class)
        public ResponseEntity<ErrorResponse> handleSecurityException(SecurityException ex, HttpServletRequest request) {
                log.warn("Sécurité : {}", ex.getMessage());
                return buildError(HttpStatus.UNAUTHORIZED, "Licence corrompue", ex.getMessage(), request);
        }

        // ==================== AUTRES HANDLERS ====================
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
                if (msg != null && msg.toLowerCase().contains("licence") &&
                        (msg.toLowerCase().contains("expiré") ||
                                msg.toLowerCase().contains("révoquée") ||
                                msg.toLowerCase().contains("aucune licence active"))) {
                log.warn("Licence invalide : {}", msg);
                return buildError(HttpStatus.FORBIDDEN, "Licence invalide", msg, request);
                }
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

        @ExceptionHandler(org.springframework.web.context.request.async.AsyncRequestTimeoutException.class)
        public ResponseEntity<ErrorResponse> handleAsyncRequestTimeout(
                AsyncRequestTimeoutException ex, HttpServletRequest request) {
                log.warn("Requête asynchrone expirée après le délai maximum autorisé.");
                return buildError(HttpStatus.SERVICE_UNAVAILABLE,
                        "Délai d'attente dépassé",
                        "La requête a pris trop de temps et a expiré. Veuillez réessayer avec un timeout plus long.",
                        request);
        }

        @ExceptionHandler(org.apache.catalina.connector.ClientAbortException.class)
        public void handleClientAbort(org.apache.catalina.connector.ClientAbortException ex, HttpServletRequest request) {
                log.warn("Connexion client interrompue (ClientAbort) : {} {}",
                        request.getMethod(), request.getRequestURI());
        }
}
