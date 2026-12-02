package sn.oas.facturation.features.facturation.data.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import sn.oas.facturation.features.main_doeuvre.data.entity.MainDoeuvre;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "lignes_facturation_main_doeuvre")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LigneFacturationMainDoeuvre {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "facturation_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties("lignesFacturationMainDoeuvres")
    private Facturation facturation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "main_doeuvre_id", nullable = false)
    private MainDoeuvre mainDoeuvre;

    @Column(nullable = false)
    private Integer nbreHeure;
    
    @Column(nullable = false)
    private Integer tarifHoraire;

    @Builder.Default
    @Column(name = "taux_remise", nullable = false, precision = 5, scale = 2)
    private BigDecimal tauxRemise = BigDecimal.ZERO;

    /** ID de la ligne source (sur Facture ou NoteDePrix) lorsqu'il s'agit d'une ligne d'avoir. */
    @Column(name = "ligne_source_id")
    private Long ligneSourceId;

    @Column(name = "date_heure_saisie", updatable = false)
    private LocalDateTime dateHeureSaisie;

    @Transient
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean dateHeureSaisieHistoriqueInconnue;

    @PrePersist
    protected void onCreate() {
        if (this.dateHeureSaisie == null && !this.dateHeureSaisieHistoriqueInconnue) this.dateHeureSaisie = LocalDateTime.now();
        if (this.nbreHeure == null) {
            this.nbreHeure = 1;
        }
        if (this.tarifHoraire == null) {
            this.tarifHoraire = 0;
        }
    }
}
