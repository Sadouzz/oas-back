package sn.oas.facturation.features.avoirTTC.data.entity;

import jakarta.persistence.*;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.facturation.data.entity.FactureTTC;
import sn.oas.facturation.features.facture.data.entity.Facture;

@Entity
@Table(name = "avoirs_ttc")
@Data
@NoArgsConstructor
@SuperBuilder
@EqualsAndHashCode(callSuper = true)
public class AvoirTTC extends FactureTTC {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "facture_id")
    @JsonIgnoreProperties({"recus", "lignesFacturationPieces", "lignesFacturationMainDoeuvres", "hibernateLazyInitializer", "handler"})
    @lombok.ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Facture facture;
}
