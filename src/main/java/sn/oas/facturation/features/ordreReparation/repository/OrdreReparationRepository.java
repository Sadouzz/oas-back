package sn.oas.facturation.features.ordreReparation.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import sn.oas.facturation.features.ordreReparation.data.entity.OrdreReparation;
import sn.oas.facturation.features.ordreReparation.data.enums.StatutOrdreReparation;

import java.util.List;
import java.util.Optional;

@Repository
public interface OrdreReparationRepository extends JpaRepository<OrdreReparation, Long> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM OrdreReparation o WHERE o.id = :id")
    Optional<OrdreReparation> findByIdForFacturation(@Param("id") Long id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM OrdreReparation o WHERE o.id = :id")
    Optional<OrdreReparation> findByIdForOrdreTravailCreation(@Param("id") Long id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM OrdreReparation f WHERE f.id = :id")
    Optional<OrdreReparation> findByIdForRestitution(@Param("id") Long id);

    @Query("SELECT f FROM OrdreReparation f JOIN FETCH f.vehicule v LEFT JOIN FETCH v.client LEFT JOIN FETCH f.client ORDER BY COALESCE(f.updatedAt, f.dateCreation) DESC, f.id DESC")
    List<OrdreReparation> findAllWithVehiculeAndClient();

    

    @Query("SELECT f FROM OrdreReparation f WHERE " +
            "LOWER(f.numero) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(f.descriptionTravaux) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(f.listeDefauts) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(f.vehicule.immatriculation) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(f.vehicule.marque) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(f.vehicule.modele) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(f.vehicule.client.firstName) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(f.vehicule.client.lastName) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
            "ORDER BY COALESCE(f.updatedAt, f.dateCreation) DESC, f.id DESC")
    List<OrdreReparation> searchOrdresReparation(@Param("keyword") String keyword);

    @Query(value = "SELECT DISTINCT o FROM OrdreReparation o " +
            "LEFT JOIN o.vehicule v LEFT JOIN o.client c LEFT JOIN v.client vc WHERE " +
            "LOWER(COALESCE(o.numero, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(COALESCE(o.descriptionTravaux, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(COALESCE(o.listeDefauts, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(COALESCE(v.immatriculation, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(COALESCE(v.marque, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(COALESCE(v.modele, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(COALESCE(c.firstName, vc.firstName, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(COALESCE(c.lastName, vc.lastName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))",
            countQuery = "SELECT COUNT(DISTINCT o) FROM OrdreReparation o " +
                    "LEFT JOIN o.vehicule v LEFT JOIN o.client c LEFT JOIN v.client vc WHERE " +
                    "LOWER(COALESCE(o.numero, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
                    "LOWER(COALESCE(o.descriptionTravaux, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
                    "LOWER(COALESCE(o.listeDefauts, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
                    "LOWER(COALESCE(v.immatriculation, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
                    "LOWER(COALESCE(v.marque, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
                    "LOWER(COALESCE(v.modele, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
                    "LOWER(COALESCE(c.firstName, vc.firstName, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
                    "LOWER(COALESCE(c.lastName, vc.lastName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))")
    Page<OrdreReparation> searchOrdresReparation(@Param("keyword") String keyword, Pageable pageable);
    List<OrdreReparation> findByVehiculeClientIdOrderByDateCreationDesc(Long clientId);
    List<OrdreReparation> findByVehiculeIdOrderByDateCreationDesc(Long vehiculeId);
    List<OrdreReparation> findByClientIdOrderByDateCreationDesc(Long clientId);
    List<OrdreReparation> findByVehiculeIdAndClientIdOrderByDateCreationDesc(Long vehiculeId, Long clientId);
    List<OrdreReparation> findByVehiculeIdAndClientIsNull(Long vehiculeId);
    @Query("select o from OrdreReparation o where o.vehicule.id = :vehicleId and (o.client.id = :clientId or (o.client is null and o.vehicule.client.id = :clientId)) order by o.dateCreation desc")
    List<OrdreReparation> findClientHistoryForVehicle(@Param("vehicleId") Long vehicleId, @Param("clientId") Long clientId);
    @Query("select o from OrdreReparation o where o.client.id = :clientId or (o.client is null and o.vehicule.client.id = :clientId) order by o.dateCreation desc")
    List<OrdreReparation> findClientHistory(@Param("clientId") Long clientId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"client", "vehicule", "vehicule.client"})
    @Query(value = "select o from OrdreReparation o where o.client.id = :clientId "
            + "or (o.client is null and o.vehicule.client.id = :clientId) "
            + "order by o.dateCreation desc, o.id desc",
            countQuery = "select count(o) from OrdreReparation o where o.client.id = :clientId "
                    + "or (o.client is null and o.vehicule.client.id = :clientId)")
    Page<OrdreReparation> findClientHistoryPage(@Param("clientId") Long clientId, Pageable pageable);
    OrdreReparation findTopByOrderByIdDesc();
    OrdreReparation findTopByNumeroStartingWithOrderByNumeroDesc(String prefix);
    boolean existsByVehiculeIdAndStatutNotIn(Long vehiculeId, List<StatutOrdreReparation> statuts);
    long countByStatut(StatutOrdreReparation statut);
    long countByStatutNotIn(List<StatutOrdreReparation> statuts);
    List<OrdreReparation> findTop5ByOrderByIdDesc();
    boolean existsByFicheAtelierId(Long ficheAtelierId);
    Optional<OrdreReparation> findFirstByFicheAtelierId(Long ficheAtelierId);
    Optional<OrdreReparation> findFirstByVehiculeIdAndStatutNotIn(Long vehiculeId, List<StatutOrdreReparation> statuts);

    @Query("SELECT ligne.piece.id AS pieceId, COALESCE(ligne.piece.designation, ligne.designationPds) AS designation, " +
            "SUM(ligne.quantite) AS quantiteTotale " +
            "FROM OrdreReparation ordre JOIN ordre.lignesOrdreReparationPieces ligne " +
            "WHERE ordre.id = :ordreReparationId " +
            "GROUP BY ligne.piece.id, COALESCE(ligne.piece.designation, ligne.designationPds)")
    List<PieceQuantiteProjection> sommerQuantitesPiecesDemandees(@Param("ordreReparationId") Long ordreReparationId);

    @Query("SELECT ligne.mainDoeuvre.id AS mainDoeuvreId, ligne.mainDoeuvre.description AS designation, " +
            "SUM(ligne.nbreHeure) AS quantiteTotale " +
            "FROM OrdreReparation ordre JOIN ordre.lignesOrdreReparationMainDoeuvres ligne " +
            "WHERE ordre.id = :ordreReparationId " +
            "GROUP BY ligne.mainDoeuvre.id, ligne.mainDoeuvre.description")
    List<MainDoeuvreQuantiteProjection> sommerQuantitesMainDoeuvreDemandees(@Param("ordreReparationId") Long ordreReparationId);

    interface PieceQuantiteProjection {
        Long getPieceId();
        String getDesignation();
        Long getQuantiteTotale();
    }

    interface MainDoeuvreQuantiteProjection {
        Long getMainDoeuvreId();
        String getDesignation();
        Long getQuantiteTotale();
    }

    // Inclut les affectations enregistrées directement sur l’ordre de travail.
    String AFFECTATION_TECHNICIEN = "(d.technicien.id = :technicienId OR t2.id = :technicienId OR EXISTS (" +
            "SELECT 1 FROM OrdreTravail ot JOIN ot.lignesTechniciens lt " +
            "WHERE ot.ordreReparation.id = f.id AND lt.technicien.id = :technicienId))";
    @Query("SELECT DISTINCT f FROM OrdreReparation f " +
            "LEFT JOIN f.diagnostic d LEFT JOIN f.techniciensReparation t2 " +
            "WHERE " + AFFECTATION_TECHNICIEN + " " +
            "ORDER BY COALESCE(f.updatedAt, f.dateCreation) DESC, f.id DESC")
    List<OrdreReparation> findByTechnicienAssigne(@Param("technicienId") Long technicienId);

    @Query(value = "SELECT DISTINCT f FROM OrdreReparation f " +
            "LEFT JOIN f.diagnostic d LEFT JOIN f.techniciensReparation t2 " +
            "WHERE " + AFFECTATION_TECHNICIEN,
           countQuery = "SELECT COUNT(DISTINCT f) FROM OrdreReparation f " +
            "LEFT JOIN f.diagnostic d LEFT JOIN f.techniciensReparation t2 " +
            "WHERE " + AFFECTATION_TECHNICIEN)
    Page<OrdreReparation> findByTechnicienAssigne(@Param("technicienId") Long technicienId, Pageable pageable);

    @Query(value = "SELECT DISTINCT f FROM OrdreReparation f " +
            "LEFT JOIN f.diagnostic d LEFT JOIN f.techniciensReparation t2 " +
            "LEFT JOIN f.vehicule v " +
            "WHERE " + AFFECTATION_TECHNICIEN + " AND (" +
            "LOWER(f.numero) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(v.immatriculation) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(v.marque) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(v.modele) LIKE LOWER(CONCAT('%', :keyword, '%')))",
           countQuery = "SELECT COUNT(DISTINCT f) FROM OrdreReparation f " +
            "LEFT JOIN f.diagnostic d LEFT JOIN f.techniciensReparation t2 " +
            "LEFT JOIN f.vehicule v " +
            "WHERE " + AFFECTATION_TECHNICIEN + " AND (" +
            "LOWER(f.numero) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(v.immatriculation) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(v.marque) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(v.modele) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    Page<OrdreReparation> searchByTechnicienAssigne(@Param("technicienId") Long technicienId, @Param("keyword") String keyword, Pageable pageable);

    @Query("SELECT COUNT(DISTINCT f) FROM OrdreReparation f " +
           "LEFT JOIN f.diagnostic d LEFT JOIN f.techniciensReparation t2 " +
           "WHERE " + AFFECTATION_TECHNICIEN + " AND f.statut IN :statuts")
    long countByTechnicienAssigneAndStatutIn(@Param("technicienId") Long technicienId, @Param("statuts") List<StatutOrdreReparation> statuts);
}
