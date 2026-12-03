package sn.oas.facturation.features.piecedetache.service;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.piecedetache.data.entity.PDP;
import sn.oas.facturation.features.piecedetache.data.entity.PieceDetache;
import sn.oas.facturation.features.piecedetache.data.entity.PieceMouvement;
import sn.oas.facturation.features.piecedetache.data.enums.TypeMouvement;
import sn.oas.facturation.features.piecedetache.dto.AjustementStockRequest;
import sn.oas.facturation.features.piecedetache.dto.EntreeStockRequest;
import sn.oas.facturation.features.piecedetache.dto.SortieStockRequest;
import sn.oas.facturation.features.piecedetache.repository.PieceDetacheRepository;
import sn.oas.facturation.features.piecedetache.repository.PieceMouvementRepository;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.entity.User;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StockServiceImpl implements StockService {

    private final PieceMouvementRepository pieceMouvementRepository;
    private final PieceDetacheRepository pieceDetacheRepository;
    private final UserRepository userRepository;
    private final StockThresholdNotificationService stockThresholdNotificationService;

    @Transactional
    @Override
    public PieceMouvement entree(EntreeStockRequest request) {
        return entree(request, null, null);
    }

    @Transactional
    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "piece_stats", allEntries = true),
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_agent_magasin", allEntries = true)
    })*/
    public PieceMouvement entree(EntreeStockRequest request, String numDocument, String typeDocument) {
        PDP pdp = sn.oas.facturation.features.user.service.GarageAccess.inCurrentGarage(getPDP(request.pieceId()));
        Agent agent = getAgentConnecte();

        if (request.quantite() == null || request.quantite() <= 0) {
            throw new IllegalArgumentException("La quantité doit être supérieure à zéro");
        }

        Double magasinAvant = pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0;
        Double atelierAvant = pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0;

        pdp.setStockMagasin(magasinAvant + request.quantite());
        pdp.setQteReelle(pdp.getStockMagasin() + pdp.getStockAtelier());
        pieceDetacheRepository.save(pdp);
        stockThresholdNotificationService.notifyIfThresholdCrossed(pdp, magasinAvant);

        String effectiveNumDocument = (numDocument != null && !numDocument.isBlank()) ? numDocument : "ENTREE";
        String effectiveTypeDocument = (typeDocument != null && !typeDocument.isBlank()) ? typeDocument : "Entrée stock";

        return pieceMouvementRepository.save(PieceMouvement.builder()
                .type(TypeMouvement.ENTREE)
                .quantite(request.quantite().doubleValue())
                .stockMagasinAvant(magasinAvant)
                .stockAtelierAvant(atelierAvant)
                .stockMagasinApres(pdp.getStockMagasin())
                .stockAtelierApres(pdp.getStockAtelier())
                .stockReelApres(pdp.getQteReelle())
                .prenom(agent != null ? agent.getFirstName() : "")
                .nom(agent != null ? agent.getLastName() : "")
                .numDocument(effectiveNumDocument)
                .typeDocument(effectiveTypeDocument)
                .numeroSerie(pdp.getReference())
                .motif(request.motif())
                .piece(pdp)
                .agent(agent)
                .build());
    }

    @Transactional
    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "piece_stats", allEntries = true),
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_agent_magasin", allEntries = true)
    })*/
    public PieceMouvement sortie(SortieStockRequest request) {
        PDP pdp = sn.oas.facturation.features.user.service.GarageAccess.inCurrentGarage(getPDP(request.pieceId()));
        Agent agent = getAgentConnecte();

        if (request.quantite() == null || request.quantite() <= 0) {
            throw new IllegalArgumentException("La quantité doit être supérieure à zéro");
        }
        Double stockMagasinDisponible = pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0;
        if (stockMagasinDisponible < request.quantite()) {
            throw new IllegalArgumentException(
                    "Stock magasin insuffisant. Disponible : " + stockMagasinDisponible);
        }

        Double magasinAvant = stockMagasinDisponible;
        Double atelierAvant = pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0;

        pdp.setStockMagasin(magasinAvant - request.quantite());
        pdp.setStockAtelier(atelierAvant + request.quantite());
        pdp.setQteReelle(pdp.getStockMagasin() + pdp.getStockAtelier());
        pieceDetacheRepository.save(pdp);

        return pieceMouvementRepository.save(PieceMouvement.builder()
                .type(TypeMouvement.SORTIE_MAGASIN_VERS_ATELIER)
                .quantite(request.quantite().doubleValue())
                .stockMagasinAvant(magasinAvant)
                .stockAtelierAvant(atelierAvant)
                .stockMagasinApres(pdp.getStockMagasin())
                .stockAtelierApres(pdp.getStockAtelier())
                .stockReelApres(pdp.getQteReelle())
                .prenom(agent != null ? agent.getFirstName() : "")
                .nom(agent != null ? agent.getLastName() : "")
                .numDocument("SORTIE")
                .typeDocument("Sortie magasin")
                .numeroSerie(pdp.getReference())
                .motif(request.motif())
                .piece(pdp)
                .agent(agent)
                .build());
    }

    @Transactional
    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "piece_stats", allEntries = true),
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_agent_magasin", allEntries = true)
    })*/
    public PieceMouvement ajustement(AjustementStockRequest request) {
        PDP pdp = sn.oas.facturation.features.user.service.GarageAccess.inCurrentGarage(getPDP(request.pieceId()));
        Agent agent = getAgentConnecte();

        if (request.stockMagasin() == null || request.stockMagasin() < 0) {
            throw new IllegalArgumentException("Le stock magasin ne peut pas être négatif");
        }
        if (request.stockAtelier() == null || request.stockAtelier() < 0) {
            throw new IllegalArgumentException("Le stock atelier ne peut pas être négatif");
        }

        Double magasinAvant = pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0;
        Double atelierAvant = pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0;
        Double quantite = Math.abs(
                (request.stockMagasin() + request.stockAtelier()) - (magasinAvant + atelierAvant));

        pdp.setStockMagasin(request.stockMagasin() != null ? request.stockMagasin().doubleValue() : 0.0);
        pdp.setStockAtelier(request.stockAtelier() != null ? request.stockAtelier().doubleValue() : 0.0);
        pdp.setQteReelle((request.stockMagasin() != null ? request.stockMagasin().doubleValue() : 0.0) + (request.stockAtelier() != null ? request.stockAtelier().doubleValue() : 0.0));
        pieceDetacheRepository.save(pdp);
        stockThresholdNotificationService.notifyIfThresholdCrossed(pdp, magasinAvant);

        return pieceMouvementRepository.save(PieceMouvement.builder()
                .type(TypeMouvement.AJUSTEMENT)
                .quantite(quantite.doubleValue())
                .stockMagasinAvant(magasinAvant)
                .stockAtelierAvant(atelierAvant)
                .stockMagasinApres(pdp.getStockMagasin())
                .stockAtelierApres(pdp.getStockAtelier())
                .stockReelApres(pdp.getQteReelle())
                .prenom(agent != null ? agent.getFirstName() : "")
                .nom(agent != null ? agent.getLastName() : "")
                .numDocument("AJUSTEMENT")
                .typeDocument("Ajustement")
                .numeroSerie(pdp.getReference())
                .motif(request.motif())
                .piece(pdp)
                .agent(agent)
                .build());
    }

    @Override
    public List<PieceMouvement> getHistoriquePiece(Long pieceId) {
        PDP pdp = getPDP(pieceId);
        return pieceMouvementRepository.findByPieceOrderByDateOperationDesc(pdp);
    }

    @Override
    public Page<PieceMouvement> getHistoriquePiece(Long pieceId, int page, int size) {
        PDP pdp = getPDP(pieceId);
        Pageable pageable = PageRequest.of(page, size);
        return pieceMouvementRepository.findByPieceOrderByDateOperationDesc(pdp, pageable);
    }

    @Override
    public List<PieceMouvement> getHistoriquePieceByType(Long pieceId, TypeMouvement type) {
        PDP pdp = getPDP(pieceId);
        return pieceMouvementRepository.findByPieceAndTypeOrderByDateOperationDesc(pdp, type);
    }

    @Override
    public Page<PieceMouvement> getHistoriquePieceByType(Long pieceId, TypeMouvement type, int page, int size) {
        PDP pdp = getPDP(pieceId);
        Pageable pageable = PageRequest.of(page, size);
        return pieceMouvementRepository.findByPieceAndTypeOrderByDateOperationDesc(pdp, type, pageable);
    }

    @Override
    public List<PieceMouvement> getHistoriqueGlobal(LocalDateTime debut, LocalDateTime fin, Long pieceId, String categorie, TypeMouvement type) {
        Specification<PieceMouvement> spec = buildFilterSpec(null, debut, fin, pieceId, categorie, type);
        Sort sort = Sort.by("dateOperation").descending().and(Sort.by("id").descending());
        return pieceMouvementRepository.findAll(spec, sort);
    }

    @Override
    public Page<PieceMouvement> getHistoriqueGlobal(LocalDateTime debut, LocalDateTime fin, Long pieceId, String categorie, TypeMouvement type, int page, int size) {
        return getHistoriqueGlobal(null, debut, fin, pieceId, categorie, type, page, size);
    }

    @Override
    public Page<PieceMouvement> getHistoriqueGlobal(String keyword, LocalDateTime debut, LocalDateTime fin, Long pieceId, String categorie, TypeMouvement type, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("dateOperation").descending().and(Sort.by("id").descending()));
        Specification<PieceMouvement> spec = buildFilterSpec(keyword, debut, fin, pieceId, categorie, type);
        return pieceMouvementRepository.findAll(spec, pageable);
    }

    private Specification<PieceMouvement> buildFilterSpec(String keyword, LocalDateTime debut, LocalDateTime fin, Long pieceId, String categorie, TypeMouvement type) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (debut != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dateOperation"), debut));
            }
            if (fin != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("dateOperation"), fin));
            }
            if (pieceId != null) {
                predicates.add(cb.equal(root.get("piece").get("id"), pieceId));
            }
            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }

            Join<Object, Object> pieceJoin = null;
            if ((categorie != null && !categorie.isBlank()) || (keyword != null && !keyword.isBlank())) {
                pieceJoin = root.join("piece", JoinType.LEFT);
            }

            if (categorie != null && !categorie.isBlank()) {
                Join<Object, Object> catJoin = pieceJoin.join("categorie", JoinType.LEFT);
                predicates.add(cb.equal(catJoin.get("nom"), categorie.trim()));
            }

            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                Join<Object, Object> agentJoin = root.join("agent", JoinType.LEFT);

                Predicate kwPredicate = cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("numDocument"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("typeDocument"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("numeroSerie"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("immatriculation"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("prenom"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("nom"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("motif"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(pieceJoin.get("designation"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(pieceJoin.get("reference"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(agentJoin.get("firstName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(agentJoin.get("lastName"), "")), pattern)
                );
                predicates.add(kwPredicate);
            }

            return predicates.isEmpty() ? cb.conjunction() : cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private PDP getPDP(Long pieceId) {
        PieceDetache piece = pieceDetacheRepository.findById(pieceId)
                .orElseThrow(() -> new RuntimeException("Pièce introuvable avec l'id : " + pieceId));
        piece = (PieceDetache) org.hibernate.Hibernate.unproxy(piece);
        if (!(piece instanceof PDP pdp)) {
            throw new IllegalArgumentException("La pièce id=" + pieceId + " n'est pas une PDP");
        }
        return pdp;
    }

    private Agent getAgentConnecte() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();
        User user = userRepository.findByUsername(username)
                .or(() -> userRepository.findByEmail(username))
                .orElseThrow(() -> new RuntimeException("Utilisateur connecté introuvable"));
        if (!(user instanceof Agent agent)) {
            throw new IllegalStateException("Cette opération requiert un compte Agent");
        }
        return agent;
    }
}
