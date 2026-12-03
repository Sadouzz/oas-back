package sn.oas.facturation.features.activityLog.service;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import sn.oas.facturation.features.activityLog.data.entity.ActivityLog;
import sn.oas.facturation.features.activityLog.dto.ActivityLogSearchCriteria;
import sn.oas.facturation.features.activityLog.repository.ActivityLogRepository;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.shared.exception.ForbiddenException;
import sn.oas.facturation.shared.exception.ResourceNotFoundException;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityLogServiceImpl implements ActivityLogService {

    private static final int MAX_PAGE_SIZE = 200;

    private final ActivityLogRepository activityLogRepository;

    @Override
    @Async("auditTaskExecutor")
    public void record(ActivityLog entry) {
        try {
            activityLogRepository.save(entry);
        } catch (Exception e) {
            // Le journal ne doit jamais faire échouer l'application.
            log.warn("Impossible d'enregistrer le journal d'activité ({} {}) : {}",
                    entry.getHttpMethod(), entry.getUri(), e.getMessage());
        }
    }

    @Override
    public Page<ActivityLog> search(ActivityLogSearchCriteria criteria, int page, int size) {
        Agent current = currentAgent();
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "timestamp"));
        return activityLogRepository.findAll(scope(current).and(filters(criteria, current)), pageable);
    }

    @Override
    public ActivityLog getById(Long id) {
        Agent current = currentAgent();
        Specification<ActivityLog> byId = (root, q, cb) -> cb.equal(root.get("id"), id);
        return activityLogRepository.findOne(scope(current).and(byId))
                .orElseThrow(() -> new ResourceNotFoundException("Entrée de journal introuvable : " + id));
    }

    @Override
    public List<String> listModules() {
        currentAgent();
        return activityLogRepository.findDistinctModules();
    }

    // ── Périmètre de visibilité ──────────────────────────────

    private Agent currentAgent() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Agent agent
                && (agent.getRole() == Role.SUPER_AGENT || agent.getRole() == Role.MASTER)) {
            return agent;
        }
        throw new ForbiddenException("Accès réservé au super agent et au master");
    }

    private Specification<ActivityLog> scope(Agent current) {
        if (current.getRole() == Role.SUPER_AGENT) {
            return (root, q, cb) -> cb.conjunction();
        }
        // MASTER : uniquement son garage, sans les actions des super agents.
        Long garageId = current.getGarage() != null ? current.getGarage().getId() : null;
        return (root, q, cb) -> {
            Predicate notSuperAgent = cb.or(
                    cb.isNull(root.get("role")),
                    cb.notEqual(root.get("role"), Role.SUPER_AGENT.name()));
            if (garageId == null) {
                return cb.equal(root.get("userId"), current.getId());
            }
            return cb.and(cb.equal(root.get("garageId"), garageId), notSuperAgent);
        };
    }

    private Specification<ActivityLog> filters(ActivityLogSearchCriteria c, Agent current) {
        return (root, q, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (c == null) {
                return cb.conjunction();
            }
            if (c.keyword() != null && !c.keyword().isBlank()) {
                String like = "%" + c.keyword().trim().toLowerCase() + "%";
                p.add(cb.or(
                        cb.like(cb.lower(root.get("login")), like),
                        cb.like(cb.lower(root.get("email")), like),
                        cb.like(cb.lower(root.get("firstName")), like),
                        cb.like(cb.lower(root.get("lastName")), like),
                        cb.like(cb.lower(root.get("ipAddress")), like),
                        cb.like(cb.lower(root.get("uri")), like),
                        cb.like(cb.lower(root.get("description")), like)));
            }
            if (c.userId() != null) {
                p.add(cb.equal(root.get("userId"), c.userId()));
            }
            if (c.role() != null && !c.role().isBlank()) {
                p.add(cb.equal(root.get("role"), c.role().trim().toUpperCase()));
            }
            if (c.actionType() != null) {
                p.add(cb.equal(root.get("actionType"), c.actionType()));
            }
            if (c.module() != null && !c.module().isBlank()) {
                p.add(cb.equal(root.get("module"), c.module().trim()));
            }
            if (c.ipAddress() != null && !c.ipAddress().isBlank()) {
                p.add(cb.equal(root.get("ipAddress"), c.ipAddress().trim()));
            }
            if (c.success() != null) {
                p.add(cb.equal(root.get("success"), c.success()));
            }
            // Le filtre par garage n'a de sens que pour le super agent (le master est déjà limité au sien).
            if (c.garageId() != null && current.getRole() == Role.SUPER_AGENT) {
                p.add(cb.equal(root.get("garageId"), c.garageId()));
            }
            if (c.dateFrom() != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("timestamp"), c.dateFrom().atStartOfDay()));
            }
            if (c.dateTo() != null) {
                p.add(cb.lessThan(root.get("timestamp"), c.dateTo().plusDays(1).atStartOfDay()));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
    }
}
