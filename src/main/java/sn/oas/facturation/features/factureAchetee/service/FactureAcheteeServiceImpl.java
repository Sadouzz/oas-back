package sn.oas.facturation.features.factureAchetee.service;

import com.cloudinary.Cloudinary;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import sn.oas.facturation.features.factureAchetee.data.entity.FactureAchetee;
import sn.oas.facturation.features.factureAchetee.dto.FactureAcheteeRequest;
import sn.oas.facturation.features.factureAchetee.repository.FactureAcheteeRepository;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.entity.User;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.shared.exception.BadRequestException;
import sn.oas.facturation.shared.exception.ResourceNotFoundException;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class FactureAcheteeServiceImpl implements FactureAcheteeService {

    private static final int MAX_PAGE_SIZE = 500;
    private static final long MAX_PDF_BYTES = 10L * 1024 * 1024;
    private static final String CLOUDINARY_FOLDER = "oas/factures-achetees";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final FactureAcheteeRepository repository;
    private final UserRepository userRepository;
    private final Cloudinary cloudinary;

    @Override
    @Transactional
    public FactureAchetee create(FactureAcheteeRequest request) {
        return create(request, null);
    }

    @Override
    @Transactional
    public FactureAchetee create(FactureAcheteeRequest request, MultipartFile pdf) {
        if (request == null) {
            throw new BadRequestException("Les informations de la facture achetée sont obligatoires.");
        }
        if (request.dateFacture() == null) {
            throw new BadRequestException("La date de la facture est obligatoire.");
        }
        if (request.montantTva() == null || request.montantTva().compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("Le montant de la TVA achetée doit être positif ou nul.");
        }

        boolean avecPdf = pdf != null && !pdf.isEmpty();
        byte[] contenuPdf = avecPdf ? lirePdfValide(pdf) : null;

        FactureAchetee entity = FactureAchetee.builder()
                .numeroFacture(request.numeroFacture() == null || request.numeroFacture().isBlank()
                        ? null : request.numeroFacture().trim())
                .dateFacture(request.dateFacture())
                .montantTva(request.montantTva().setScale(2, RoundingMode.HALF_UP))
                .agent(resolveCurrentAgent())
                .build();

        if (avecPdf) {
            Map<?, ?> resultat = envoyerSurCloudinary(contenuPdf);
            entity.setPdfNom(nomFichierPdf(pdf.getOriginalFilename()));
            entity.setPdfUrl((String) resultat.get("secure_url"));
            entity.setPdfPublicId((String) resultat.get("public_id"));
            entity.setPdfTaille((long) contenuPdf.length);
        }

        try {
            return repository.save(entity);
        } catch (RuntimeException e) {
            supprimerSurCloudinary(entity.getPdfPublicId());
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PdfJoint getPdf(Long id) {
        FactureAchetee facture = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Facture achetée introuvable avec l'id : " + id));
        if (facture.getPdfUrl() == null || facture.getPdfUrl().isBlank()) {
            throw new ResourceNotFoundException("Aucun PDF n'est joint à cette facture achetée.");
        }
        try {
            HttpResponse<byte[]> reponse = HTTP.send(
                    HttpRequest.newBuilder(URI.create(facture.getPdfUrl())).timeout(Duration.ofSeconds(30)).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            if (reponse.statusCode() != 200) {
                throw new IllegalStateException("statut HTTP " + reponse.statusCode());
            }
            String nom = facture.getPdfNom() != null ? facture.getPdfNom() : "facture-achetee-" + id + ".pdf";
            return new PdfJoint(nom, reponse.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Récupération du PDF interrompue.", e);
        } catch (Exception e) {
            log.error("Impossible de récupérer le PDF de la facture achetée {} : {}", id, e.getMessage());
            throw new IllegalStateException("Impossible de récupérer le PDF de la facture achetée.", e);
        }
    }

    private byte[] lirePdfValide(MultipartFile pdf) {
        if (pdf.getSize() > MAX_PDF_BYTES) {
            throw new BadRequestException("Le PDF dépasse la taille maximale autorisée (10 Mo).");
        }
        byte[] contenu;
        try {
            contenu = pdf.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("Impossible de lire le fichier joint.");
        }
        // Signature d'un fichier PDF : "%PDF-"
        if (contenu.length < 5 || contenu[0] != '%' || contenu[1] != 'P' || contenu[2] != 'D'
                || contenu[3] != 'F' || contenu[4] != '-') {
            throw new BadRequestException("Le fichier joint doit être un PDF.");
        }
        return contenu;
    }

    private Map<?, ?> envoyerSurCloudinary(byte[] contenu) {
        try {
            Map<String, Object> params = new HashMap<>();
            params.put("folder", CLOUDINARY_FOLDER);
            // "raw" : le PDF est servi tel quel (le type "image" peut bloquer la diffusion des PDF).
            params.put("resource_type", "raw");
            return cloudinary.uploader().upload(contenu, params);
        } catch (Exception e) {
            log.error("Échec de l'envoi du PDF de facture achetée sur Cloudinary : {}", e.getMessage(), e);
            throw new IllegalStateException("Échec de l'envoi du PDF. Réessayez.", e);
        }
    }

    private void supprimerSurCloudinary(String publicId) {
        if (publicId == null || publicId.isBlank()) return;
        try {
            cloudinary.uploader().destroy(publicId, Map.of("resource_type", "raw"));
        } catch (Exception e) {
            log.warn("Impossible de supprimer le PDF Cloudinary {} : {}", publicId, e.getMessage());
        }
    }

    private static String nomFichierPdf(String original) {
        if (original == null || original.isBlank()) return "facture.pdf";
        String nom = original.replace('\\', '/');
        nom = nom.substring(nom.lastIndexOf('/') + 1).trim();
        if (nom.isEmpty()) return "facture.pdf";
        if (nom.length() > 200) nom = nom.substring(nom.length() - 200);
        return nom.toLowerCase(Locale.ROOT).endsWith(".pdf") ? nom : nom + ".pdf";
    }

    @Override
    @Transactional(readOnly = true)
    public Page<FactureAchetee> getByMonth(YearMonth month, int page, int size) {
        YearMonth target = month != null ? month : YearMonth.now();
        int effectivePage = Math.max(0, page);
        int effectiveSize = size > 0 ? Math.min(size, MAX_PAGE_SIZE) : 10;
        LocalDate debut = target.atDay(1);
        LocalDate fin = target.atEndOfMonth();
        return repository.findByDateFactureBetweenOrderByDateFactureDescIdDesc(
                debut, fin, PageRequest.of(effectivePage, effectiveSize));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        FactureAchetee existing = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Facture achetée introuvable avec l'id : " + id));
        repository.delete(existing);
        supprimerSurCloudinary(existing.getPdfPublicId());
    }

    private Agent resolveCurrentAgent() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null || "anonymousUser".equals(auth.getName())) {
            return null;
        }
        String username = auth.getName();
        User user = userRepository.findFirstByUsernameOrEmail(username, username).orElse(null);
        return (user instanceof Agent agent) ? agent : null;
    }
}
