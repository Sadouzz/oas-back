package sn.oas.facturation.features.notification.data.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "client_email_templates")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClientEmailTemplateConfig {

    @Id
    @Column(name = "code", length = 60, nullable = false)
    private String code;

    @Column(name = "libelle", length = 150, nullable = false)
    private String libelle;

    @Column(name = "eyebrow", length = 120, nullable = false)
    private String eyebrow;

    @Column(name = "title", length = 200, nullable = false)
    private String title;

    @Column(name = "intro", columnDefinition = "TEXT", nullable = false)
    private String intro;

    @Column(name = "section_title", length = 150, nullable = false)
    private String sectionTitle;

    @Column(name = "section_body", columnDefinition = "TEXT", nullable = false)
    private String sectionBody;

    @Column(name = "footer_note", columnDefinition = "TEXT", nullable = false)
    private String footerNote;

    @Column(name = "placeholders_disponibles", length = 300)
    private String placeholdersDisponibles;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = LocalDateTime.now();
    }
}
