package sn.oas.facturation.features.activityLog.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import sn.oas.facturation.features.activityLog.data.entity.ActivityLog;
import sn.oas.facturation.features.activityLog.data.enums.ActionType;
import sn.oas.facturation.features.activityLog.service.ActivityLogService;
import sn.oas.facturation.features.connectionHistory.service.ConnectionHistoryService;
import sn.oas.facturation.features.technicien.data.entity.Technicien;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.entity.User;
import sn.oas.facturation.features.user.data.enums.Role;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Trace chaque requête API d'un utilisateur authentifié dans le journal d'activité.
 * <p>
 * Volontairement non annoté {@code @Component} : il est instancié dans {@code WebSecurityConfig}
 * et placé après le filtre JWT, pour que l'utilisateur soit déjà connu. Enregistré aussi au
 * niveau servlet, il s'exécuterait avant l'authentification et ne verrait personne.
 */
@Slf4j
public class ActivityLogFilter extends OncePerRequestFilter {

    private static final List<String> EXCLUDED_PREFIXES = List.of(
            "/swagger-ui", "/v3/api-docs", "/swagger-resources", "/webjars",
            "/actuator", "/ws", "/ws-raw", "/error", "/favicon",
            // Notifications non tracées : appels répétés (polling) sans intérêt pour le journal
            "/api/notifications");

    private static final Set<String> SKIPPED_SEGMENTS = Set.of("api", "admin");
    private static final Pattern ID_SEGMENT = Pattern.compile("^(\\d+|[0-9a-fA-F-]{32,36})$");
    private static final Pattern SENSITIVE_PARAM = Pattern.compile("(?i).*(password|pwd|token|secret).*");
    private static final Pattern DOWNLOAD_HINT = Pattern.compile("(?i).*(pdf|download|telecharger|export|print|imprimer).*");

    private final ActivityLogService activityLogService;
    private final ConnectionHistoryService connectionHistoryService;

    public ActivityLogFilter(ActivityLogService activityLogService, ConnectionHistoryService connectionHistoryService) {
        this.activityLogService = activityLogService;
        this.connectionHistoryService = connectionHistoryService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        if (path == null || "/".equals(path)) {
            return true;
        }
        return EXCLUDED_PREFIXES.stream().anyMatch(path::startsWith);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long start = System.currentTimeMillis();
        boolean failed = false;
        try {
            chain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException e) {
            failed = true;
            throw e;
        } finally {
            try {
                ActivityLog entry = buildEntry(request, response, start, failed);
                if (entry != null) {
                    activityLogService.record(entry);
                }
            } catch (Exception e) {
                log.warn("Journal d'activité ignoré pour {} {} : {}", request.getMethod(), request.getRequestURI(), e.getMessage());
            }
        }
    }

    private ActivityLog buildEntry(HttpServletRequest request, HttpServletResponse response, long start, boolean failed) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof User user)) {
            return null; // requêtes anonymes : non tracées (les logins sont dans l'historique de connexion)
        }

        String method = request.getMethod().toUpperCase(Locale.ROOT);
        String uri = request.getRequestURI();
        List<String> segments = meaningfulSegments(uri);
        String module = segments.isEmpty() ? null : segments.get(0);
        String resourceId = segments.stream().filter(s -> ID_SEGMENT.matcher(s).matches()).findFirst().orElse(null);
        String lastSegment = segments.isEmpty() ? null : segments.get(segments.size() - 1);
        String subAction = lastSegment != null && !lastSegment.equals(module) && !ID_SEGMENT.matcher(lastSegment).matches()
                ? lastSegment : null;

        ActionType actionType = actionType(method, uri);
        int status = failed && response.getStatus() < 400 ? 500 : response.getStatus();

        return ActivityLog.builder()
                .userId(user.getId())
                .login(user.getUsername())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .role(roleOf(user))
                .garageId(garageOf(user, request))
                .ipAddress(connectionHistoryService.getClientIp(request))
                .userAgent(truncate(request.getHeader("User-Agent"), 500))
                .httpMethod(method)
                .uri(truncate(uri, 1000))
                .queryString(truncate(maskQuery(request.getQueryString()), 2000))
                .module(truncate(module, 100))
                .actionType(actionType)
                .resourceId(truncate(resourceId, 100))
                .description(truncate(describe(actionType, module, resourceId, subAction), 500))
                .statusCode(status)
                .success(status < 400)
                .durationMs(System.currentTimeMillis() - start)
                .timestamp(LocalDateTime.now())
                .build();
    }

    // ── Déduction des informations ───────────────────────────

    private static List<String> meaningfulSegments(String uri) {
        List<String> result = new ArrayList<>();
        for (String s : uri.split("/")) {
            if (!s.isBlank() && !SKIPPED_SEGMENTS.contains(s.toLowerCase(Locale.ROOT))) {
                result.add(s);
            }
        }
        return result;
    }

    private static ActionType actionType(String method, String uri) {
        return switch (method) {
            case "GET" -> DOWNLOAD_HINT.matcher(uri).matches() ? ActionType.TELECHARGEMENT : ActionType.CONSULTATION;
            case "POST" -> ActionType.CREATION;
            case "PUT", "PATCH" -> ActionType.MODIFICATION;
            case "DELETE" -> ActionType.SUPPRESSION;
            default -> ActionType.AUTRE;
        };
    }

    private static String describe(ActionType type, String module, String resourceId, String subAction) {
        String target = (module != null ? module : "application") + (resourceId != null ? " #" + resourceId : "");
        if (subAction != null && type != ActionType.CONSULTATION && type != ActionType.TELECHARGEMENT) {
            return "Action « " + subAction + " » : " + target;
        }
        return switch (type) {
            case CONSULTATION -> resourceId != null
                    ? "Consultation du détail : " + target + (subAction != null ? " (" + subAction + ")" : "")
                    : "Consultation de la liste : " + target + (subAction != null ? " (" + subAction + ")" : "");
            case TELECHARGEMENT -> "Téléchargement : " + target;
            case CREATION -> "Création : " + target;
            case MODIFICATION -> "Modification : " + target;
            case SUPPRESSION -> "Suppression : " + target;
            default -> "Action : " + target;
        };
    }

    private static String roleOf(User user) {
        if (user instanceof Agent agent && agent.getRole() != null) {
            return agent.getRole().name();
        }
        return user.getType() != null ? user.getType().name() : null;
    }

    private static Long garageOf(User user, HttpServletRequest request) {
        if (user instanceof Agent agent) {
            if (agent.getRole() == Role.SUPER_AGENT) {
                return parseLong(request.getHeader("X-Garage-ID")); // garage sur lequel il agit
            }
            return agent.getGarage() != null ? agent.getGarage().getId() : null;
        }
        if (user instanceof Technicien technicien) {
            return technicien.getGarage() != null ? technicien.getGarage().getId() : null;
        }
        return parseLong(request.getHeader("X-Garage-ID"));
    }

    private static Long parseLong(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Masque les valeurs des paramètres sensibles (mots de passe, jetons). */
    private static String maskQuery(String query) {
        if (query == null || query.isBlank()) return null;
        List<String> parts = new ArrayList<>();
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            String key = eq >= 0 ? pair.substring(0, eq) : pair;
            parts.add(eq >= 0 && SENSITIVE_PARAM.matcher(key).matches() ? key + "=***" : pair);
        }
        return String.join("&", parts);
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }
}
