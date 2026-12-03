package sn.oas.facturation.features.activityLog.dto;

import lombok.Builder;
import sn.oas.facturation.features.activityLog.data.entity.ActivityLog;
import sn.oas.facturation.features.activityLog.data.enums.ActionType;

import java.time.LocalDateTime;

@Builder
public record ActivityLogResponse(
        Long id,
        Long userId,
        String login,
        String email,
        String firstName,
        String lastName,
        String role,
        Long garageId,
        String ipAddress,
        String userAgent,
        String httpMethod,
        String uri,
        String queryString,
        String module,
        ActionType actionType,
        String resourceId,
        String description,
        Integer statusCode,
        boolean success,
        Long durationMs,
        LocalDateTime timestamp
) {
    public static ActivityLogResponse from(ActivityLog a) {
        if (a == null) return null;
        return ActivityLogResponse.builder()
                .id(a.getId())
                .userId(a.getUserId())
                .login(a.getLogin())
                .email(a.getEmail())
                .firstName(a.getFirstName())
                .lastName(a.getLastName())
                .role(a.getRole())
                .garageId(a.getGarageId())
                .ipAddress(a.getIpAddress())
                .userAgent(a.getUserAgent())
                .httpMethod(a.getHttpMethod())
                .uri(a.getUri())
                .queryString(a.getQueryString())
                .module(a.getModule())
                .actionType(a.getActionType())
                .resourceId(a.getResourceId())
                .description(a.getDescription())
                .statusCode(a.getStatusCode())
                .success(a.isSuccess())
                .durationMs(a.getDurationMs())
                .timestamp(a.getTimestamp())
                .build();
    }
}
