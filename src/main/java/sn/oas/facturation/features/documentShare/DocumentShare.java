package sn.oas.facturation.features.documentShare;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "document_shares", indexes = @Index(columnList = "expires_at"))
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
class DocumentShare {
    @Id
    @Column(length = 64)
    private String tokenHash;
    @Column(nullable = false)
    private Long garageId;
    @Column(nullable = false)
    private Long documentId;
    @Column(nullable = false, length = 20)
    private String documentType;
    @Column(nullable = false)
    private String proofHash;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
    @Column(nullable = false)
    private int attempts;
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] pdf;
}
