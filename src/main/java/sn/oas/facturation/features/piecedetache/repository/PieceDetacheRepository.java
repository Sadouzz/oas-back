package sn.oas.facturation.features.piecedetache.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;
import sn.oas.facturation.features.piecedetache.data.entity.PieceDetache;
import sn.oas.facturation.features.piecedetache.data.enums.TypePiece;

import java.util.List;

@Repository
public interface PieceDetacheRepository extends JpaRepository<PieceDetache, Long>, JpaSpecificationExecutor<PieceDetache> {

    @Query("""
            SELECT new sn.oas.facturation.features.piecedetache.dto.LigneInventaire(
                p.id, p.designation, p.reference, c.nom, p.stockMagasin, p.stockAtelier, p.qteReelle, p.seuilMinimum)
            FROM PDP p LEFT JOIN p.categorie c
            WHERE p.statut = sn.oas.facturation.features.piecedetache.data.enums.StatutPiece.ACTIF
                AND (:tousGarages = true OR p.garage.id = :garageId)
                AND (LOWER(p.designation) LIKE :keyword OR LOWER(p.reference) LIKE :keyword OR LOWER(c.nom) LIKE :keyword)
            """)
    Page<sn.oas.facturation.features.piecedetache.dto.LigneInventaire> rechercherInventaire(
            @Param("garageId") Long garageId, @Param("tousGarages") boolean tousGarages,
            @Param("keyword") String keyword, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PieceDetache p WHERE p.id = :id")
    java.util.Optional<PieceDetache> findByIdForUpdate(@Param("id") Long id);

    boolean existsByGarageIdAndReferenceIgnoreCase(Long garageId, String reference);
    boolean existsByReferenceIgnoreCase(String reference);

    boolean existsByGarageIdAndDesignationIgnoreCase(Long garageId, String designation);
    boolean existsByDesignationIgnoreCase(String designation);

    boolean existsByGarageIdAndReferenceIgnoreCaseAndIdNot(Long garageId, String reference, Long id);
    boolean existsByReferenceIgnoreCaseAndIdNot(String reference, Long id);

    boolean existsByGarageIdAndDesignationIgnoreCaseAndIdNot(Long garageId, String designation, Long id);
    boolean existsByDesignationIgnoreCaseAndIdNot(String designation, Long id);

    List<PieceDetache> findByType(TypePiece type);
    Page<PieceDetache> findByType(TypePiece type, Pageable pageable);

    @Query("SELECT p FROM PieceDetache p WHERE " +
            "LOWER(p.reference) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(p.designation) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(p.categorie.nom) LIKE LOWER(CONCAT('%', :keyword, '%'))")
    List<PieceDetache> searchPieces(@Param("keyword") String keyword);

    @Query("SELECT p FROM PieceDetache p WHERE " +
            "LOWER(p.reference) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(p.designation) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(p.categorie.nom) LIKE LOWER(CONCAT('%', :keyword, '%'))")
    Page<PieceDetache> searchPieces(@Param("keyword") String keyword, Pageable pageable);

    @Query(value = "SELECT CASE WHEN COUNT(*) > 0 THEN true ELSE false END FROM (" +
            "SELECT 1 FROM lignes_ordre_reparation_piece WHERE piece_id = :id UNION ALL " +
            "SELECT 1 FROM lignes_facturation_piece WHERE piece_id = :id UNION ALL " +
            "SELECT 1 FROM ligne_bon_de_commande WHERE piece_detachee_id = :id UNION ALL " +
            "SELECT 1 FROM lignes_bon_de_sortie_piece WHERE piece_id = :id UNION ALL " +
            "SELECT 1 FROM piece_mouvements WHERE piece_id = :id" +
            ") AS usages", nativeQuery = true)
    boolean isPieceUsed(@Param("id") Long id);

    @Query(value = "SELECT DISTINCT id FROM (" +
            "SELECT piece_id as id FROM lignes_ordre_reparation_piece UNION " +
            "SELECT piece_id as id FROM lignes_facturation_piece UNION " +
            "SELECT piece_detachee_id as id FROM ligne_bon_de_commande UNION " +
            "SELECT piece_id as id FROM lignes_bon_de_sortie_piece UNION " +
            "SELECT piece_id as id FROM piece_mouvements" +
            ") AS all_usages WHERE id IS NOT NULL", nativeQuery = true)
    List<Long> getUsedPiecesIds();
}
