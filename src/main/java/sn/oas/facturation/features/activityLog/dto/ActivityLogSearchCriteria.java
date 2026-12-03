package sn.oas.facturation.features.activityLog.dto;

import lombok.Builder;
import sn.oas.facturation.features.activityLog.data.enums.ActionType;

import java.time.LocalDate;

@Builder
public record ActivityLogSearchCriteria(
        String keyword,
        Long userId,
        String role,
        ActionType actionType,
        String module,
        String ipAddress,
        Boolean success,
        Long garageId,
        LocalDate dateFrom,
        LocalDate dateTo
) {
}
