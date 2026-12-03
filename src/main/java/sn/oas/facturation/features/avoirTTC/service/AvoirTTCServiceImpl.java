package sn.oas.facturation.features.avoirTTC.service;

import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import sn.oas.facturation.features.user.service.GarageAccess;
import sn.oas.facturation.features.pdfGenerator.service.PdfLayout;
import sn.oas.facturation.features.pdfGenerator.service.OasBrandedPdfPageEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.oas.facturation.features.avoirTTC.data.entity.AvoirTTC;
import sn.oas.facturation.features.avoirTTC.dto.AvoirTTCCreateRequest;
import sn.oas.facturation.features.avoirTTC.repository.AvoirTTCRepository;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationMainDoeuvre;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationPiece;
import sn.oas.facturation.features.facturation.data.enums.StatutFacturation;
import sn.oas.facturation.features.facturation.dto.AvoirUpdateRequest;
import sn.oas.facturation.features.facturation.dto.DocumentRetournableResponseDto;
import sn.oas.facturation.features.facturation.service.AvoirRetourSupport;
import sn.oas.facturation.features.facture.data.entity.Facture;
import sn.oas.facturation.features.facture.data.enums.StatutPaiement;
import sn.oas.facturation.features.facture.repository.FactureRepository;
import sn.oas.facturation.features.fiscal.service.FiscalConfigurationService;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.repository.GarageRepository;
import sn.oas.facturation.features.pdfGenerator.service.HtmlToPdfService;
import sn.oas.facturation.features.pdfGenerator.service.OasBrandedPdfPageEvent;
import sn.oas.facturation.features.pdfGenerator.service.PdfLayout;
import sn.oas.facturation.features.recu.dto.DocumentRecuDto;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.entity.User;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;
import sn.oas.facturation.shared.OrdreAffichageLignes;
import sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService;
import sn.oas.facturation.shared.documentNumber.DocumentType;
import sn.oas.facturation.shared.exception.BadRequestException;
import sn.oas.facturation.shared.exception.ResourceNotFoundException;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class AvoirTTCServiceImpl implements AvoirTTCService {

    private final AvoirTTCRepository avoirTTCRepository;
    private final FactureRepository factureRepository;
    private final UserRepository userRepository;
    private final GarageRepository garageRepository;
    private final DocumentNumberGeneratorService documentNumberGeneratorService;
    private final HtmlToPdfService htmlToPdfService;
    private final FiscalConfigurationService fiscalConfigurationService;
    private final AvoirRetourSupport avoirRetourSupport;

    private Agent getAgentConnecte() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getName() != null) {
            User user = userRepository.findByUsername(auth.getName())
                    .or(() -> userRepository.findByEmail(auth.getName()))
                    .orElse(null);
            return (user instanceof Agent agent) ? agent : null;
        }
        return null;
    }

    private Garage getGarageConnecte(Agent agent) {
        if (agent != null && agent.getGarage() != null) {
            return agent.getGarage();
        }
        var attributes = (org.springframework.web.context.request.ServletRequestAttributes)
                org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attributes != null) {
            String garageIdHeader = attributes.getRequest().getHeader("X-Garage-ID");
            if (garageIdHeader != null && !garageIdHeader.isEmpty()) {
                try {
                    Garage g = garageRepository.findById(Long.parseLong(garageIdHeader)).orElse(null);
                    if (g != null) return g;
                } catch (Exception ignored) {}
            }
        }
        Garage g = documentNumberGeneratorService.getCurrentGarage();
        if (g != null) return g;
        return garageRepository.findAll().stream().findFirst().orElse(null);
    }

    @Override
    @Transactional
    public AvoirTTC create(AvoirTTCCreateRequest request) {
        if (request == null || request.getFactureId() == null) {
            throw new BadRequestException("L'identifiant de la facture d'origine est obligatoire pour créer un avoir TTC.");
        }

        Facture facture = factureRepository.findByIdForPaiement(request.getFactureId()).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Facture introuvable avec l'id : " + request.getFactureId()));
        if (facture.getStatut() == StatutFacturation.ANNULEE) {
            throw new BadRequestException("Impossible de créer un avoir sur une facture annulée.");
        }

        Agent agent = getAgentConnecte();
        Garage garage = facture.getGarage() != null ? facture.getGarage() : getGarageConnecte(agent);
        Client client = avoirRetourSupport.resolveClient(facture);
        Vehicule vehicule = avoirRetourSupport.resolveVehicule(facture);
        Double kilometrage = request.getKilometrage() != null
                ? request.getKilometrage()
                : (facture.getKilometrage() != null ? facture.getKilometrage() : 0.0);

        String numero = documentNumberGeneratorService.generateNextNumber(garage, DocumentType.AT);
        List<AvoirTTC> avoirsExistants = avoirTTCRepository.findByFactureIdOrderByDateCreationDesc(facture.getId());

        AvoirTTC avoirTTC = AvoirTTC.builder()
                .numero(numero)
                .facture(facture)
                .client(client)
                .vehicule(vehicule)
                .ordreReparation(facture.getOrdreReparation())
                .bonDeCommande(facture.getBonDeCommande())
                .agent(agent)
                .garage(garage)
                .kilometrage(kilometrage)
                .remarque(request.getRemarque())
                .statut(StatutFacturation.ACCEPTE)
                .montantTotal(BigDecimal.ZERO)
                .montantHT(BigDecimal.ZERO)
                .montantTVA(BigDecimal.ZERO)
                .montantTimbre(BigDecimal.ZERO)
                .montantTTC(BigDecimal.ZERO)
                .build();

        var lignesCalculees = avoirRetourSupport.preparerEtAppliquerLignesRetour(
                facture,
                avoirTTC,
                "Avoir TTC",
                agent,
                vehicule,
                avoirsExistants,
                request.getLignesPieces(),
                request.getLignesMainDoeuvres());

        appliquerMontants(avoirTTC, facture, lignesCalculees);
        avoirTTC.setLignesFacturationPieces(lignesCalculees.lignesPieces());
        avoirTTC.setLignesFacturationMainDoeuvres(lignesCalculees.lignesMainDoeuvres());

        AvoirTTC saved = avoirTTCRepository.saveAndFlush(avoirTTC);
        recalculerResteEtStatutFacture(facture);
        if (client != null) {
            avoirRetourSupport.synchroniserRecuEnCours(client.getId());
        }
        return saved;
    }

    /** Montants de l'avoir à partir des lignes retournées et des paramètres fiscaux de la facture d'origine. */
    private void appliquerMontants(AvoirTTC avoir, Facture facture, AvoirRetourSupport.LignesRetourCalculees lignes) {
        BigDecimal tauxRemiseClient = avoirRetourSupport.nz(facture.getTauxRemiseClient());
        BigDecimal montantRemiseClient = lignes.piecesNet()
                .multiply(tauxRemiseClient)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal montantHT = lignes.piecesNet()
                .subtract(montantRemiseClient)
                .add(lignes.mainDoeuvreNet());

        boolean tvaApplicable = facture.getTvaApplicable() != null
                ? facture.getTvaApplicable()
                : (facture.getMontantTVA() != null && facture.getMontantTVA().signum() > 0);

        BigDecimal montantTVA = BigDecimal.ZERO;
        if (tvaApplicable) {
            if (facture.getMontantHT() != null && facture.getMontantHT().signum() > 0 && facture.getMontantTVA() != null) {
                montantTVA = montantHT.multiply(facture.getMontantTVA())
                        .divide(facture.getMontantHT(), 2, RoundingMode.HALF_UP);
            } else {
                montantTVA = fiscalConfigurationService.calculateRate(
                        montantHT, fiscalConfigurationService.getCurrent().getTvaRate());
            }
        }

        BigDecimal montantTimbre = BigDecimal.ZERO;
        if (!tvaApplicable && facture.getMontantTimbre() != null && facture.getMontantTimbre().signum() > 0) {
            if (facture.getTimbreFiscalRate() != null) {
                montantTimbre = fiscalConfigurationService.calculateRate(montantHT, facture.getTimbreFiscalRate());
            } else if (facture.getMontantHT() != null && facture.getMontantHT().signum() > 0) {
                montantTimbre = montantHT.multiply(facture.getMontantTimbre())
                        .divide(facture.getMontantHT(), 2, RoundingMode.HALF_UP);
            }
        }

        BigDecimal montantTTC = montantHT.add(montantTVA);
        BigDecimal montantTotal = montantTTC.add(montantTimbre);

        avoir.setTauxRemiseClient(tauxRemiseClient);
        avoir.setMontantRemiseClient(montantRemiseClient);
        avoir.setMontantHT(montantHT);
        avoir.setTvaApplicable(tvaApplicable);
        avoir.setMontantTVA(montantTVA);
        avoir.setMontantTimbre(montantTimbre);
        avoir.setMontantTTC(montantTTC);
        avoir.setMontantTotal(montantTotal);
    }

    @Override
    @Transactional
    public AvoirTTC update(Long id, AvoirUpdateRequest request) {
        if (request == null) {
            throw new BadRequestException("Le contenu de la modification de l'avoir TTC est obligatoire.");
        }
        AvoirTTC avoir = avoirTTCRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Avoir TTC non trouvé avec l'id : " + id));
        if (avoir.getStatut() == StatutFacturation.ANNULEE) {
            throw new BadRequestException("Impossible de modifier un avoir annulé.");
        }
        if (avoir.getFacture() == null) {
            throw new BadRequestException("L'avoir " + avoir.getNumero() + " n'est rattaché à aucune facture.");
        }
        Facture facture = factureRepository.findByIdForPaiement(avoir.getFacture().getId()).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Facture introuvable avec l'id : " + avoir.getFacture().getId()));
        if (facture.getDateValidation() != null) {
            throw new BadRequestException("Impossible de modifier un avoir rattaché à une facture déjà validée ("
                    + facture.getNumero() + ").");
        }

        List<AvoirTTC> autresAvoirs = avoirTTCRepository.findByFactureIdOrderByDateCreationDesc(facture.getId())
                .stream().filter(a -> !a.getId().equals(avoir.getId())).toList();

        var lignesCalculees = avoirRetourSupport.modifierLignesRetour(
                facture, avoir, "Avoir TTC", getAgentConnecte(), autresAvoirs,
                request.getLignesPieces(), request.getLignesMainDoeuvres());

        appliquerMontants(avoir, facture, lignesCalculees);
        if (request.getKilometrage() != null) avoir.setKilometrage(request.getKilometrage());
        if (request.getRemarque() != null) avoir.setRemarque(request.getRemarque());

        AvoirTTC saved = avoirTTCRepository.saveAndFlush(avoir);
        recalculerResteEtStatutFacture(facture);
        Client client = avoirRetourSupport.resolveClient(facture);
        if (client != null) {
            avoirRetourSupport.synchroniserRecuEnCours(client.getId());
        }
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvoirTTC> getByFactureId(Long factureId) {
        factureRepository.findById(factureId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Facture introuvable avec l'id : " + factureId));
        return avoirTTCRepository.findByFactureIdOrderByDateCreationDesc(factureId);
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentRetournableResponseDto getLignesRetournables(Long factureId) {
        return getLignesRetournables(factureId, null);
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentRetournableResponseDto getLignesRetournables(Long factureId, Long exclureAvoirId) {
        Facture facture = factureRepository.findById(factureId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Facture introuvable avec l'id : " + factureId));
        // En modification, l'avoir édité est exclu : ses quantités redeviennent disponibles.
        List<AvoirTTC> avoirs = avoirTTCRepository.findByFactureIdOrderByDateCreationDesc(factureId).stream()
                .filter(a -> exclureAvoirId == null || !exclureAvoirId.equals(a.getId()))
                .toList();

        boolean tvaApplicable = facture.getTvaApplicable() != null
                ? facture.getTvaApplicable()
                : (facture.getMontantTVA() != null && facture.getMontantTVA().signum() > 0);

        BigDecimal tauxTvaEffectif = BigDecimal.ZERO;
        if (tvaApplicable && facture.getMontantHT() != null && facture.getMontantHT().signum() > 0 && facture.getMontantTVA() != null) {
            tauxTvaEffectif = facture.getMontantTVA()
                    .multiply(BigDecimal.valueOf(100))
                    .divide(facture.getMontantHT(), 2, RoundingMode.HALF_UP);
        }

        BigDecimal paye = avoirRetourSupport.nz(facture.getMontantPaye());
        BigDecimal reste = DocumentRecuDto.reste(facture.getResteAPayer(), facture.getMontantTotal(), paye);

        return avoirRetourSupport.construireRetournables(
                facture,
                "FACTURE",
                facture.getMontantHT(),
                facture.getMontantTVA(),
                facture.getMontantTimbre(),
                facture.getMontantTTC(),
                paye,
                reste,
                tvaApplicable,
                tauxTvaEffectif,
                facture.getTimbreFiscalRate(),
                avoirRetourSupport.nz(facture.getTauxRemiseClient()),
                avoirs);
    }

    @Override
    @Transactional(readOnly = true)
    public AvoirTTC getById(Long id) {
        return avoirTTCRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new sn.oas.facturation.shared.exception.ResourceNotFoundException("Avoir TTC non trouvé avec l'id : " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AvoirTTC> getAll(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("id").descending());
        return avoirTTCRepository.findAll(pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvoirTTC> getAll() {
        return avoirTTCRepository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvoirTTC> search(String keyword) {
        return avoirTTCRepository.searchAvoirsTTC(keyword);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AvoirTTC> search(String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("id").descending());
        return avoirTTCRepository.searchAvoirsTTC(keyword, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvoirTTC> getRecentAvoirs() {
        return avoirTTCRepository.findTop5ByOrderByDateCreationDesc();
    }

    @Override
    @Transactional
    public void delete(Long id) {
        AvoirTTC avoir = avoirTTCRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Avoir TTC non trouvé avec l'id : " + id));

        Facture facture = avoir.getFacture() != null
                ? factureRepository.findByIdForPaiement(avoir.getFacture().getId()).map(GarageAccess::inCurrentGarage).orElse(null)
                : null;
        if (facture != null && facture.getDateValidation() != null) {
            throw new BadRequestException("Impossible de supprimer un avoir rattaché à une facture déjà validée ("
                    + facture.getNumero() + ").");
        }

        avoirRetourSupport.annulerEntreesStockAvoir(avoir, "Avoir TTC", getAgentConnecte());
        avoirTTCRepository.delete(avoir);
        avoirTTCRepository.flush();

        if (facture != null) {
            recalculerResteEtStatutFacture(facture);
            Client client = avoirRetourSupport.resolveClient(facture);
            if (client != null) {
                avoirRetourSupport.synchroniserRecuEnCours(client.getId());
            }
        }
    }

    private void recalculerResteEtStatutFacture(Facture facture) {
        BigDecimal totalFacture = avoirRetourSupport.nz(facture.getMontantTotal());
        BigDecimal totalPaye = avoirRetourSupport.nz(facture.getMontantPaye());
        BigDecimal totalAvoirs = avoirRetourSupport.nz(avoirTTCRepository.sumMontantTotalByFactureId(facture.getId()));
        BigDecimal nouveauReste = totalFacture.subtract(totalPaye).subtract(totalAvoirs).max(BigDecimal.ZERO);

        facture.setResteAPayer(nouveauReste);
        if (nouveauReste.compareTo(BigDecimal.ZERO) == 0) {
            // Passe en statut A_VALIDER (statutPaiement = PAYE avec dateValidation = null) ;
            // la validation finale (dateValidation != null) reste exclusivement déclenchée par l'utilisateur.
            facture.setStatutPaiement(StatutPaiement.PAYE);
        } else {
            facture.setStatutPaiement(totalPaye.signum() > 0 ? StatutPaiement.PARTIEL : StatutPaiement.NON_PAYE);
            facture.setDateValidation(null);
        }
        factureRepository.save(facture);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] generatePdf(Long id) {
        return generatePdf(id, PdfLayout.AVEC_ENTETE);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] generatePdf(Long id, String layoutKey) {
        String layout = PdfLayout.normalize(layoutKey);
        boolean withHeader = PdfLayout.AVEC_ENTETE.equals(layout);
        AvoirTTC a = avoirTTCRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new sn.oas.facturation.shared.exception.ResourceNotFoundException("Avoir TTC non trouvé avec l'id : " + id));

        Vehicule templateVehicle = avoirRetourSupport.resolveVehicule(a);
        Client templateClient = avoirRetourSupport.resolveClient(a);
        String factureNum = a.getFacture() != null ? templateValue(a.getFacture().getNumero()) : "";

        byte[] configured = htmlToPdfService.genererTemplatePdfSiConfigure("AVOIR_TTC", layout, Map.ofEntries(
                Map.entry("numero", templateValue(a.getNumero())),
                Map.entry("factureNumero", factureNum),
                Map.entry("date", templateValue(a.getDateCreation())),
                Map.entry("clientNom", templateClient == null ? "" : templateValue(templateClient.getFirstName() + " " + templateClient.getLastName())),
                Map.entry("immatriculation", templateVehicle == null ? "" : templateValue(templateVehicle.getImmatriculation())),
                Map.entry("marque", templateVehicle == null ? "" : templateValue(templateVehicle.getMarque())),
                Map.entry("modele", templateVehicle == null ? "" : templateValue(templateVehicle.getModele())),
                Map.entry("montantHT", templateValue(a.getMontantHT())),
                Map.entry("montantTTC", templateValue(a.getMontantTTC())),
                Map.entry("montantTotal", templateValue(a.getMontantTotal())),
                Map.entry("remarque", templateValue(a.getRemarque()))));
        if (configured != null) return configured;

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        Document document = withHeader
                ? new Document(PageSize.A4, 34, 34, 105, 78)
                : new Document(PageSize.A4, 40, 40, 40, 40);

        try {
            PdfWriter writer = PdfWriter.getInstance(document, baos);
            if (withHeader) writer.setPageEvent(new OasBrandedPdfPageEvent());
            document.open();

            Font fontTitre = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
            Font fontSousTitre = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            Font fontTexte = FontFactory.getFont(FontFactory.HELVETICA, 10);
            Font fontHeader = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE);

            Paragraph titre = new Paragraph("AVOIR TTC", fontTitre);
            titre.setAlignment(Element.ALIGN_CENTER);
            titre.setSpacingAfter(20);
            document.add(titre);

            document.add(new Paragraph("N° : " + a.getNumero(), fontSousTitre));
            if (a.getFacture() != null) {
                document.add(new Paragraph("Réf. Facture : " + a.getFacture().getNumero(), fontSousTitre));
            }
            document.add(new Paragraph("Date : " + a.getDateCreation(), fontTexte));
            if (a.getAgent() != null) {
                document.add(new Paragraph("Agent : " + a.getAgent().getFirstName() + " " + a.getAgent().getLastName(), fontTexte));
            }

            if (templateClient != null) {
                document.add(new Paragraph("Client : " + templateClient.getFirstName() + " " + templateClient.getLastName(), fontTexte));
            }
            if (templateVehicle != null) {
                document.add(new Paragraph("Véhicule : " + (templateVehicle.getMarque() != null ? templateVehicle.getMarque() : "") + " "
                        + (templateVehicle.getModele() != null ? templateVehicle.getModele() : "") + " (Immat: " + templateVehicle.getImmatriculation() + ")",
                        fontTexte));
            }

            document.add(new Paragraph("Kilométrage : " + a.getKilometrage(), fontTexte));
            if (a.getBonDeCommande() != null) {
                document.add(new Paragraph("Réf. Bon de Commande : " + a.getBonDeCommande().getNumero(), fontTexte));
            }
            document.add(new Paragraph("Remarque : " + (a.getRemarque() != null ? a.getRemarque() : ""), fontTexte));
            document.add(new Paragraph(" "));

            if (a.getLignesFacturationPieces() != null && !a.getLignesFacturationPieces().isEmpty()) {
                document.add(new Paragraph("Pièces retournées :", fontSousTitre));
                document.add(new Paragraph(" "));

                PdfPTable tablePieces = new PdfPTable(5);
                tablePieces.setWidthPercentage(100);
                tablePieces.setWidths(new float[] { 4f, 1.2f, 1.8f, 1.5f, 2f });

                String[] headersPieces = { "Désignation", "Quantité", "Prix Unitaire", "Remise (%)", "Total net" };
                for (String header : headersPieces) {
                    PdfPCell cell = new PdfPCell(new Phrase(header, fontHeader));
                    cell.setBackgroundColor(Color.DARK_GRAY);
                    cell.setPadding(5);
                    tablePieces.addCell(cell);
                }

                for (LigneFacturationPiece ligne : OrdreAffichageLignes.plusRecentesEnPremier(
                        a.getLignesFacturationPieces(), LigneFacturationPiece::getId)) {
                    String ref = ligne.getPiece() != null ? ligne.getPiece().getDesignation()
                            : (ligne.getDesignationPds() != null ? ligne.getDesignationPds() : "N/A");
                    BigDecimal brut = BigDecimal.valueOf((long) ligne.getQuantite() * ligne.getPrix());
                    BigDecimal net = avoirRetourSupport.montantNet(brut, ligne.getTauxRemise());
                    tablePieces.addCell(new Phrase(ref, fontTexte));
                    tablePieces.addCell(new Phrase(String.valueOf(ligne.getQuantite()), fontTexte));
                    tablePieces.addCell(new Phrase(String.valueOf(ligne.getPrix()), fontTexte));
                    tablePieces.addCell(new Phrase(String.valueOf(avoirRetourSupport.nz(ligne.getTauxRemise())), fontTexte));
                    tablePieces.addCell(new Phrase(net.stripTrailingZeros().toPlainString(), fontTexte));
                }
                document.add(tablePieces);
                document.add(new Paragraph(" "));
            }

            if (a.getLignesFacturationMainDoeuvres() != null && !a.getLignesFacturationMainDoeuvres().isEmpty()) {
                document.add(new Paragraph("Main d'Œuvre retournée :", fontSousTitre));
                document.add(new Paragraph(" "));

                PdfPTable tableMo = new PdfPTable(5);
                tableMo.setWidthPercentage(100);
                tableMo.setWidths(new float[] { 4f, 1.2f, 1.8f, 1.5f, 2f });

                String[] headersMo = { "Catégorie", "Heures", "Tarif Horaire", "Remise (%)", "Total net" };
                for (String header : headersMo) {
                    PdfPCell cell = new PdfPCell(new Phrase(header, fontHeader));
                    cell.setBackgroundColor(Color.DARK_GRAY);
                    cell.setPadding(5);
                    tableMo.addCell(cell);
                }

                for (LigneFacturationMainDoeuvre ligne : a.getLignesFacturationMainDoeuvres()) {
                    String cat = ligne.getMainDoeuvre() != null && ligne.getMainDoeuvre().getCategorie() != null
                            ? ligne.getMainDoeuvre().getCategorie().getNom()
                            : "N/A";
                    BigDecimal brut = BigDecimal.valueOf((long) ligne.getNbreHeure() * ligne.getTarifHoraire());
                    BigDecimal net = avoirRetourSupport.montantNet(brut, ligne.getTauxRemise());
                    tableMo.addCell(new Phrase(cat, fontTexte));
                    tableMo.addCell(new Phrase(String.valueOf(ligne.getNbreHeure()), fontTexte));
                    tableMo.addCell(new Phrase(String.valueOf(ligne.getTarifHoraire()), fontTexte));
                    tableMo.addCell(new Phrase(String.valueOf(avoirRetourSupport.nz(ligne.getTauxRemise())), fontTexte));
                    tableMo.addCell(new Phrase(net.stripTrailingZeros().toPlainString(), fontTexte));
                }
                document.add(tableMo);
                document.add(new Paragraph(" "));
            }

            if (a.getMontantRemiseClient() != null && a.getMontantRemiseClient().signum() > 0) {
                document.add(new Paragraph("Remise compte client sur les pièces (" + a.getTauxRemiseClient() + " %) : "
                        + a.getMontantRemiseClient(), fontTexte));
            }
            document.add(new Paragraph("Montant HT : " + a.getMontantHT(), fontSousTitre));
            document.add(new Paragraph("TVA : " + (Boolean.FALSE.equals(a.getTvaApplicable()) ? "Non appliquée" : a.getMontantTVA()), fontTexte));
            document.add(new Paragraph("Timbre : " + a.getMontantTimbre(), fontTexte));

            BigDecimal totalAffiche = a.getMontantTotal() != null ? a.getMontantTotal() : a.getMontantTTC();
            Paragraph totalTTC = new Paragraph("Montant Total : " + totalAffiche, fontTitre);
            totalTTC.setSpacingBefore(10);
            totalTTC.setAlignment(Element.ALIGN_RIGHT);
            document.add(totalTTC);

        } catch (Exception e) {
            log.error("Erreur lors de la génération du PDF de l'avoir TTC", e);
            throw new RuntimeException("Erreur lors de la génération du PDF", e);
        } finally {
            document.close();
        }

        return baos.toByteArray();
    }

    private String templateValue(Object value) {
        return value == null ? "" : value.toString();
    }
}
