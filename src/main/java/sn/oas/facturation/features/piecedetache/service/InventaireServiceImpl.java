package sn.oas.facturation.features.piecedetache.service;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.piecedetache.data.entity.PDP;
import sn.oas.facturation.features.piecedetache.data.entity.PieceDetache;
import sn.oas.facturation.features.piecedetache.data.entity.PieceMouvement;
import sn.oas.facturation.features.piecedetache.data.enums.TypeMouvement;
import sn.oas.facturation.features.piecedetache.dto.InventaireRequest;
import sn.oas.facturation.features.piecedetache.dto.InventaireResponse;
import sn.oas.facturation.features.piecedetache.repository.PieceDetacheRepository;
import sn.oas.facturation.features.piecedetache.repository.PieceMouvementRepository;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.entity.User;

@Service
@RequiredArgsConstructor
public class InventaireServiceImpl implements InventaireService {

    private final PieceDetacheRepository pieceDetacheRepository;
    private final StockThresholdNotificationService stockThresholdNotificationService;
    private final PieceMouvementRepository pieceMouvementRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<sn.oas.facturation.features.piecedetache.dto.LigneInventaire> lister(
            String keyword, int page, int size) {
        Agent agent = getAgentConnecte();
        boolean tousGarages = agent.getRole() == sn.oas.facturation.features.user.data.enums.Role.SUPER_AGENT;
        if (!tousGarages && agent.getGarage() == null) {
            throw new org.springframework.security.access.AccessDeniedException("Aucun garage associé à votre compte.");
        }
        Long garageId = agent.getGarage() == null ? -1L : agent.getGarage().getId();
        return pieceDetacheRepository.rechercherInventaire(garageId, tousGarages,
                "%" + keyword.trim().toLowerCase(java.util.Locale.ROOT) + "%",
                org.springframework.data.domain.PageRequest.of(page, Math.min(size, 100),
                        org.springframework.data.domain.Sort.by("id").descending()));
    }

    @Transactional
    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "piece_stats", allEntries = true),
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_agent_magasin", allEntries = true)
    })*/
    public InventaireResponse compterPiece(InventaireRequest request) {
        Agent agent = getAgentConnecte();
        PDP pdp = getPDP(request.pieceId());
        if (agent.getRole() != sn.oas.facturation.features.user.data.enums.Role.SUPER_AGENT
                && (agent.getGarage() == null || pdp.getGarage() == null
                    || !agent.getGarage().getId().equals(pdp.getGarage().getId()))) {
            throw new org.springframework.security.access.AccessDeniedException("Pièce hors du périmètre de votre garage.");
        }
        validerRequest(request);

        Double stockMagasin = pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0;
        Double stockAtelier = pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0;
        Double ecartMagasin = request.stockMagasinPhysique() - stockMagasin;
        Double ecartAtelier = request.stockAtelierPhysique() - stockAtelier;

        boolean aUnEcart = ecartMagasin != 0 || ecartAtelier != 0;

        if (!aUnEcart) {
            return new InventaireResponse(
                    pdp.getId(), pdp.getReference(), pdp.getDesignation(),
                    stockMagasin, stockAtelier,
                    request.stockMagasinPhysique(), request.stockAtelierPhysique(),
                    0.0, 0.0, false //, (PieceMouvement) null
            );
        }

        Double quantite = Math.abs(ecartMagasin) + Math.abs(ecartAtelier);

        pdp.setStockMagasin(request.stockMagasinPhysique());
        pdp.setStockAtelier(request.stockAtelierPhysique());
        pdp.setQteReelle(request.stockMagasinPhysique() + request.stockAtelierPhysique());
        pieceDetacheRepository.save(pdp);
        stockThresholdNotificationService.notifyIfThresholdCrossed(pdp, stockMagasin);

        PieceMouvement mouvement = pieceMouvementRepository.save(PieceMouvement.builder()
                .type(TypeMouvement.INVENTAIRE)
                .quantite(quantite)
                .stockMagasinAvant(stockMagasin)
                .stockAtelierAvant(stockAtelier)
                .stockMagasinApres(request.stockMagasinPhysique())
                .stockAtelierApres(request.stockAtelierPhysique())
                .stockReelApres(pdp.getQteReelle())
                .prenom(agent != null ? agent.getFirstName() : "")
                .nom(agent != null ? agent.getLastName() : "")
                .numDocument("INVENTAIRE")
                .typeDocument("Inventaire")
                .numeroSerie(pdp.getReference())
                .motif("Ajustement suite inventaire physique")
                .piece(pdp)
                .garage(pdp.getGarage())
                .agent(agent)
                .build());

        return new InventaireResponse(
                pdp.getId(), pdp.getReference(), pdp.getDesignation(),
                stockMagasin, stockAtelier,
                request.stockMagasinPhysique(), request.stockAtelierPhysique(),
                ecartMagasin, ecartAtelier,
                true //, mouvement
        );
    }

    private PDP getPDP(Long pieceId) {
        PieceDetache piece = pieceDetacheRepository.findByIdForUpdate(pieceId)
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

    private void validerRequest(InventaireRequest request) {
        if (request.pieceId() == null) {
            throw new IllegalArgumentException("L'identifiant de la pièce est obligatoire");
        }
        if (request.stockMagasinPhysique() == null || request.stockMagasinPhysique() < 0) {
            throw new IllegalArgumentException("Le stock magasin physique ne peut pas être négatif");
        }
        if (request.stockAtelierPhysique() == null || request.stockAtelierPhysique() < 0) {
            throw new IllegalArgumentException("Le stock atelier physique ne peut pas être négatif");
        }
    }
}
