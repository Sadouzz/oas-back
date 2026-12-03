package sn.oas.facturation.features.avoirHT.data.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import sn.oas.facturation.shared.tenant.TenantAware;
import sn.oas.facturation.shared.tenant.TenantListener;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.facturation.data.entity.FactureHT;
import sn.oas.facturation.features.noteDePrix.data.entity.NoteDePrix;

@Entity
@Table(name = "avoirs_ht")
@Data
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@EqualsAndHashCode(callSuper = true)
@EntityListeners(TenantListener.class)
@FilterDef(name = "garageFilter", parameters = @ParamDef(name = "garageId", type = Long.class))
@Filter(name = "garageFilter", condition = "garage_id = :garageId")
public class AvoirHT extends FactureHT implements TenantAware {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "note_de_prix_id")
    @JsonIgnoreProperties({"lignesFacturationPieces", "lignesFacturationMainDoeuvres", "hibernateLazyInitializer", "handler"})
    @lombok.ToString.Exclude
    @EqualsAndHashCode.Exclude
    private NoteDePrix noteDePrix;
}
