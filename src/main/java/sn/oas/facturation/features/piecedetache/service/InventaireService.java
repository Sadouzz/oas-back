package sn.oas.facturation.features.piecedetache.service;

import sn.oas.facturation.features.piecedetache.dto.InventaireRequest;
import sn.oas.facturation.features.piecedetache.dto.InventaireResponse;

public interface InventaireService {
    org.springframework.data.domain.Page<sn.oas.facturation.features.piecedetache.dto.LigneInventaire> lister(
            String keyword, int page, int size);

    InventaireResponse compterPiece(InventaireRequest request);
}