package sn.oas.facturation.features.factureAchetee.service;

import org.springframework.data.domain.Page;
import org.springframework.web.multipart.MultipartFile;
import sn.oas.facturation.features.factureAchetee.data.entity.FactureAchetee;
import sn.oas.facturation.features.factureAchetee.dto.FactureAcheteeRequest;

import java.time.YearMonth;

public interface FactureAcheteeService {

    FactureAchetee create(FactureAcheteeRequest request);

    /** Crée la facture achetée en y joignant éventuellement le PDF de la facture fournisseur. */
    FactureAchetee create(FactureAcheteeRequest request, MultipartFile pdf);

    /** Contenu du PDF joint à la facture achetée. */
    PdfJoint getPdf(Long id);

    record PdfJoint(String nomFichier, byte[] contenu) {
    }

    Page<FactureAchetee> getByMonth(YearMonth month, int page, int size);

    void delete(Long id);
}
