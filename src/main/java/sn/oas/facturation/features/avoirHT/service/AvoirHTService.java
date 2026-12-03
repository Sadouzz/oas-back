package sn.oas.facturation.features.avoirHT.service;

import org.springframework.data.domain.Page;
import sn.oas.facturation.features.avoirHT.data.entity.AvoirHT;
import sn.oas.facturation.features.avoirHT.dto.request.AvoirHTCreateRequest;
import sn.oas.facturation.features.facturation.dto.AvoirUpdateRequest;
import sn.oas.facturation.features.facturation.dto.DocumentRetournableResponseDto;

import java.util.List;

public interface AvoirHTService {
    AvoirHT create(AvoirHTCreateRequest request);
    AvoirHT update(Long id, AvoirUpdateRequest request);
    AvoirHT getById(Long id);

    List<AvoirHT> getByNoteDePrixId(Long noteDePrixId);
    DocumentRetournableResponseDto getLignesRetournables(Long noteDePrixId);
    DocumentRetournableResponseDto getLignesRetournables(Long noteDePrixId, Long exclureAvoirId);

    Page<AvoirHT> getAll(int page, int size);
    List<AvoirHT> getAll();

    List<AvoirHT> search(String keyword);
    Page<AvoirHT> search(String keyword, int page, int size);

    List<AvoirHT> getRecentAvoirs();

    void delete(Long id);

    byte[] generatePdf(Long id);
    byte[] generatePdf(Long id, String layoutKey);
}
