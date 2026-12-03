package sn.oas.facturation.features.activityLog.data.entity;

import jakarta.persistence.*;
import lombok.*;
import sn.oas.facturation.features.activityLog.data.enums.ActionType;

import java.time.LocalDateTime;

/**
 * Journal d'activité : une ligne par requête API effectuée par un utilisateur authentifié
 * (consultation de liste, détail, création, modification, suppression, téléchargement...).
 * Différent de l'historique de connexion, qui ne trace que les tentatives de login.
 */
@Entity
@Table(name = "activity_logs", indexes = {
        @Index(name = "idx_activity_logs_timestamp", columnList = "timestamp"),
        @Index(name = "idx_activity_logs_user_id", columnList = "user_id"),
        @Index(name = "idx_activity_logs_garage_id", columnList = "garage_id")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ActivityLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    /** Login (username) de l'utilisateur. */
    @Column(length = 150)
    private String login;

    @Column(length = 150)
    private String email;

    @Column(name = "first_name", length = 150)
    private String firstName;

    @Column(name = "last_name", length = 150)
    private String lastName;

    /** Rôle de l'agent (SUPER_AGENT, MASTER...) ou type d'utilisateur (CLIENT, TECHNICIEN). */
    @Column(length = 50)
    private String role;

    /** Garage concerné par l'action (garage de l'utilisateur, ou garage sélectionné par le super agent). */
    @Column(name = "garage_id")
    private Long garageId;

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Column(name = "user_agent", length = 500)
    private String userAgent;

    @Column(name = "http_method", length = 10)
    private String httpMethod;

    @Column(length = 1000)
    private String uri;

    @Column(name = "query_string", length = 2000)
    private String queryString;

    /** Module fonctionnel (factures, clients, proformas...), déduit de l'URL. */
    @Column(length = 100)
    private String module;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", length = 30)
    private ActionType actionType;

    @Column(name = "resource_id", length = 100)
    private String resourceId;

    @Column(length = 500)
    private String description;

    @Column(name = "status_code")
    private Integer statusCode;

    private boolean success;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(nullable = false)
    private LocalDateTime timestamp;
}
