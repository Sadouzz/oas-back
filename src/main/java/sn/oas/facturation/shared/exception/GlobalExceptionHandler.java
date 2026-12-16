package sn.oas.facturation.shared.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import sn.oas.facturation.shared.dto.ErrorResponse;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleResourceNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        log.warn("Ressource non trouvée - correlationId={} URI: {}", correlationId(request), request.getRequestURI());
        ErrorResponse error = error(
                HttpStatus.NOT_FOUND.value(),
                "Not Found",
                ApiErrorMessages.publicMessage(ex),
                request.getRequestURI(), correlationId(request)
        );
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
    }

    @ExceptionHandler(ResourceAlreadyExistsException.class)
    public ResponseEntity<ErrorResponse> handleResourceAlreadyExists(ResourceAlreadyExistsException ex, HttpServletRequest request) {
        log.warn("Conflit de ressource - correlationId={} URI: {}", correlationId(request), request.getRequestURI());
        ErrorResponse error = error(
                HttpStatus.CONFLICT.value(),
                "Conflict",
                ApiErrorMessages.publicMessage(ex),
                request.getRequestURI(), correlationId(request)
        );
        return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ErrorResponse> handleBadRequest(BadRequestException ex, HttpServletRequest request) {
        log.warn("Requête invalide - correlationId={} URI: {}", correlationId(request), request.getRequestURI());
        ErrorResponse error = error(
                HttpStatus.BAD_REQUEST.value(),
                "Bad Request",
                ApiErrorMessages.publicMessage(ex),
                request.getRequestURI(), correlationId(request)
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        log.warn("Argument invalide - correlationId={} URI: {}", correlationId(request), request.getRequestURI());
        ErrorResponse error = error(
                HttpStatus.BAD_REQUEST.value(),
                "Bad Request",
                ApiErrorMessages.publicMessage(ex),
                request.getRequestURI(), correlationId(request)
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ErrorResponse> handleIllegalState(IllegalStateException ex, HttpServletRequest request) {
        log.warn("État invalide - correlationId={} URI: {}", correlationId(request), request.getRequestURI());
        ErrorResponse error = error(
                HttpStatus.BAD_REQUEST.value(),
                "Bad Request",
                ApiErrorMessages.publicMessage(ex),
                request.getRequestURI(), correlationId(request)
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
    }

    @ExceptionHandler({BadCredentialsException.class, AuthenticationException.class, UnauthorizedException.class})
    public ResponseEntity<ErrorResponse> handleAuthentication(Exception ex, HttpServletRequest request) {
        log.warn("Échec d'authentification - correlationId={} URI: {}", correlationId(request), request.getRequestURI());
        ErrorResponse error = error(
                HttpStatus.UNAUTHORIZED.value(),
                "Unauthorized",
                "Identifiants invalides ou session expirée",
                request.getRequestURI(), correlationId(request)
        );
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(error);
    }

    @ExceptionHandler({AccessDeniedException.class, ForbiddenException.class})
    public ResponseEntity<ErrorResponse> handleAccessDenied(Exception ex, HttpServletRequest request) {
        log.warn("Accès refusé - correlationId={} URI: {}", correlationId(request), request.getRequestURI());
        ErrorResponse error = error(
                HttpStatus.FORBIDDEN.value(),
                "Forbidden",
                "Vous n'avez pas les autorisations nécessaires pour accéder à cette ressource",
                request.getRequestURI(), correlationId(request)
        );
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(error);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationExceptions(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            errors.put(fieldName, errorMessage);
        });

        log.warn("Erreur de validation des champs : {} - URI: {}", errors, request.getRequestURI());
        ErrorResponse errorResponse = error(
                HttpStatus.BAD_REQUEST.value(),
                "Validation Error",
                "Erreur de validation sur les champs soumis",
                request.getRequestURI(),
                correlationId(request),
                errors
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorResponse);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        log.warn("Méthode HTTP non supportée - correlationId={} URI: {}", correlationId(request), request.getRequestURI());
        ErrorResponse error = error(
                HttpStatus.METHOD_NOT_ALLOWED.value(),
                "Method Not Allowed",
                "La méthode HTTP demandée n'est pas disponible pour cette ressource.",
                request.getRequestURI(), correlationId(request)
        );
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(error);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSize(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        String correlationId = correlationId(request);
        log.warn("Upload refusé car il dépasse la taille maximale - correlationId={} URI: {}", correlationId, request.getRequestURI());
        ErrorResponse error = error(
                HttpStatus.PAYLOAD_TOO_LARGE.value(),
                "Payload Too Large",
                "Chaque fichier doit faire au maximum 10 Mo.",
                request.getRequestURI(),
                correlationId
        );
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(error);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        Throwable rootCause = ex.getMostSpecificCause();
        String rootMsg = rootCause != null ? rootCause.getMessage() : ex.getMessage();
        log.error("Violation d'intégrité des données - correlationId={} URI: {}", correlationId(request), request.getRequestURI(), ex);

        String message = "Une contrainte d'intégrité a été violée (doublon ou référence invalide).";
        if (rootMsg != null) {
            String lower = rootMsg.toLowerCase();
            if (lower.contains("immatriculation")) {
                message = "Un véhicule avec cette immatriculation existe déjà.";
            } else if (lower.contains("numero_chassis") || lower.contains("numerochassis")) {
                message = "Un véhicule avec ce numéro de châssis existe déjà.";
            } else if (lower.contains("telephone") || lower.contains("phone")) {
                message = "Ce numéro de téléphone est déjà utilisé.";
            } else if (lower.contains("email")) {
                message = "Cette adresse email est déjà utilisée.";
            }
        }

        ErrorResponse error = error(
                HttpStatus.CONFLICT.value(),
                "Conflict",
                message,
                request.getRequestURI(), correlationId(request)
        );
        return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponse> handleRuntimeException(RuntimeException ex, HttpServletRequest request) {
        log.error("Erreur d'exécution - correlationId={} URI: {}", correlationId(request), request.getRequestURI(), ex);
        ErrorResponse error = error(
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                "Internal Server Error",
                ApiErrorMessages.GENERIC,
                request.getRequestURI(), correlationId(request)
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
    }

    @ExceptionHandler({
            org.springframework.web.context.request.async.AsyncRequestNotUsableException.class,
            org.apache.catalina.connector.ClientAbortException.class
    })
    public void handleClientAbortException(Exception ex, HttpServletRequest request) {
        log.debug("Connexion client interrompue (ClientAbort/ClosedChannel) sur {} : {}", request.getRequestURI(), ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGlobalException(Exception ex, HttpServletRequest request) {
        log.error("Erreur interne inattendue sur {}: ", request.getRequestURI(), ex);
        ErrorResponse error = error(
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                "Internal Server Error",
                ApiErrorMessages.GENERIC,
                request.getRequestURI(), correlationId(request)
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
    }

    private ErrorResponse error(int status, String title, String message, String path, String correlationId) {
        ErrorResponse error = ErrorResponse.of(status, title, message, path);
        error.setCorrelationId(correlationId);
        return error;
    }

    private ErrorResponse error(int status, String title, String message, String path, String correlationId,
            Map<String, String> validationErrors) {
        ErrorResponse error = ErrorResponse.of(status, title, message, path, validationErrors);
        error.setCorrelationId(correlationId);
        return error;
    }

    private String correlationId(HttpServletRequest request) {
        Object existing = request.getAttribute("oas.correlationId");
        if (existing instanceof String value && !value.isBlank()) return value;
        String requestId = request.getRequestId();
        String correlationId = requestId == null || requestId.isBlank()
                ? java.util.UUID.randomUUID().toString()
                : requestId;
        request.setAttribute("oas.correlationId", correlationId);
        return correlationId;
    }
}
