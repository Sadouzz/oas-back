package sn.oas.facturation.features.activityLog.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import sn.oas.facturation.features.activityLog.data.enums.ActionType;
import sn.oas.facturation.features.activityLog.dto.ActivityLogResponse;
import sn.oas.facturation.features.activityLog.dto.ActivityLogSearchCriteria;
import sn.oas.facturation.features.activityLog.service.ActivityLogService;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/activity-logs")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('SUPER_AGENT', 'MASTER')")
@Tag(name = "Journal d'activité", description = "Historique de toutes les actions des utilisateurs (super agent et master uniquement)")
public class ActivityLogController {

    private final ActivityLogService activityLogService;

    @GetMapping
    @Operation(summary = "Lister le journal d'activité avec filtres et pagination (le plus récent d'abord)")
    public ResponseEntity<Page<ActivityLogResponse>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) ActionType actionType,
            @RequestParam(required = false) String module,
            @RequestParam(required = false) String ipAddress,
            @RequestParam(required = false) Boolean success,
            @RequestParam(required = false) Long garageId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        ActivityLogSearchCriteria criteria = ActivityLogSearchCriteria.builder()
                .keyword(keyword)
                .userId(userId)
                .role(role)
                .actionType(actionType)
                .module(module)
                .ipAddress(ipAddress)
                .success(success)
                .garageId(garageId)
                .dateFrom(dateFrom)
                .dateTo(dateTo)
                .build();
        return ResponseEntity.ok(activityLogService.search(criteria, page, size).map(ActivityLogResponse::from));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Détail d'une entrée du journal")
    public ResponseEntity<ActivityLogResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ActivityLogResponse.from(activityLogService.getById(id)));
    }

    @GetMapping("/modules")
    @Operation(summary = "Modules présents dans le journal (pour le filtre)")
    public ResponseEntity<List<String>> modules() {
        return ResponseEntity.ok(activityLogService.listModules());
    }

    @GetMapping("/action-types")
    @Operation(summary = "Types d'action possibles (pour le filtre)")
    public ResponseEntity<List<ActionType>> actionTypes() {
        return ResponseEntity.ok(Arrays.asList(ActionType.values()));
    }
}
