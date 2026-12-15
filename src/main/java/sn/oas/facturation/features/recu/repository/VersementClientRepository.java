package sn.oas.facturation.features.recu.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.oas.facturation.features.noteDePrix.dto.PaiementNoteDePrixResponse;
import java.util.List;
import sn.oas.facturation.features.recu.data.entity.VersementClient;

@Repository
public interface VersementClientRepository extends JpaRepository<VersementClient, Long> {
    @Query("""
            select new sn.oas.facturation.features.noteDePrix.dto.PaiementNoteDePrixResponse(
                -l.id, l.montant, v.modePaiement, v.dateVersement, null)
            from VersementClient v join v.lignes l
            where l.noteDePrix.id = :noteId and v.garage.id = :garageId and v.dateAnnulation is null
            order by v.dateVersement desc, l.id desc
            """)
    List<PaiementNoteDePrixResponse> paiementsNote(@Param("noteId") Long noteId, @Param("garageId") Long garageId);
}
