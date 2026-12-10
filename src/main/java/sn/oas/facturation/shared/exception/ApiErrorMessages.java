package sn.oas.facturation.shared.exception;

import org.springframework.security.access.AccessDeniedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/** Public-safe error messages for controller-level exception handling. */
public final class ApiErrorMessages {

    private static final Logger log = LoggerFactory.getLogger(ApiErrorMessages.class);
    private static final ThreadLocal<String> CORRELATION_ID = new ThreadLocal<>();

    public static final String GENERIC = "Une erreur est survenue. Réessayez plus tard ou contactez le support.";
    public static final String FORBIDDEN = "Vous n'avez pas les autorisations nécessaires pour cette opération.";

    private ApiErrorMessages() {}

    public static String publicMessage(Throwable exception) {
        if (exception instanceof AccessDeniedException || exception instanceof ForbiddenException) {
            CORRELATION_ID.remove();
            return FORBIDDEN;
        }
        if (exception instanceof ResourceNotFoundException
                || exception instanceof ResourceAlreadyExistsException
                || exception instanceof BadRequestException
                || exception instanceof UnauthorizedException
                || exception instanceof IllegalArgumentException
                || exception instanceof IllegalStateException) {
            String message = safeDomainMessage(exception.getMessage());
            if (!GENERIC.equals(message)) {
                CORRELATION_ID.remove();
                return message;
            }
        }
        String correlationId = UUID.randomUUID().toString();
        CORRELATION_ID.set(correlationId);
        log.error("Exception interne convertie en erreur API - correlationId={}", correlationId, exception);
        return GENERIC;
    }

    public static String consumeCorrelationId() {
        String correlationId = CORRELATION_ID.get();
        CORRELATION_ID.remove();
        return correlationId;
    }

    private static String safeDomainMessage(String message) {
        if (message == null || message.isBlank()) return GENERIC;
        String normalized = message.replaceAll("[\\r\\n\\t]", " ").trim();
        String lower = normalized.toLowerCase(java.util.Locale.ROOT);
        if (normalized.length() > 240
                || lower.contains("/home/")
                || lower.contains("/etc/")
                || lower.contains("jdbc:")
                || lower.contains("select ")
                || lower.contains("insert into ")
                || lower.contains("update ")
                || lower.contains("org.hibernate")
                || lower.matches(".*\\.java:\\d+.*")) {
            return GENERIC;
        }
        return normalized;
    }
}
