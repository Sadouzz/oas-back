package sn.oas.facturation.features.ficheAtelier.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.oas.facturation.features.ficheAtelier.data.entity.FicheAtelier;

import java.util.Optional;

@Repository
public interface FicheAtelierRepository extends JpaRepository<FicheAtelier, Long> {
    Optional<FicheAtelier> findByRendezVousId(Long rendezVousId);
    boolean existsByRendezVousId(Long rendezVousId);
    boolean existsByOrdreReparationId(Long ordreReparationId);

    boolean existsByVehiculeIdAndIdGreaterThan(Long vehiculeId, Long id);

    @Query("select count(f) > 0 from FicheAtelier f left join f.rendezVous r left join f.ordreReparation o " +
            "where f.vehicule.id = :vehiculeId " +
            "and (o.id is null or (o.statut <> sn.oas.facturation.features.ordreReparation.data.enums.StatutOrdreReparation.LIVRE " +
            "and o.dateRestitution is null)) " +
            "and (o.id is not null or r.id is null or r.statut not in " +
            "(sn.oas.facturation.features.rendezvous.data.enums.RendezVousStatus.ANNULE, " +
            "sn.oas.facturation.features.rendezvous.data.enums.RendezVousStatus.REFUSE))")
    boolean existsOpenForVehicule(@Param("vehiculeId") Long vehiculeId);
}
