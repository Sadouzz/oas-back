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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.avoirTTC.data.entity.AvoirTTC;
import sn.oas.facturation.features.avoirTTC.dto.AvoirTTCCreateRequest;
import sn.oas.facturation.features.avoirTTC.repository.AvoirTTCRepository;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationMainDoeuvre;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationPiece;
import sn.oas.facturation.features.facturation.data.enums.StatutFacturation;
import sn.oas.facturation.features.facturation.dto.LigneFacturationMainDoeuvreRequest;
import sn.oas.facturation.features.facturation.dto.LigneFacturationPieceRequest;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.repository.GarageRepository;
import sn.oas.facturation.features.main_doeuvre.data.entity.MainDoeuvre;
import sn.oas.facturation.features.main_doeuvre.repository.MainDoeuvreRepository;
import sn.oas.facturation.features.piecedetache.data.entity.PDP;
import sn.oas.facturation.features.piecedetache.data.entity.PieceDetache;
import sn.oas.facturation.features.piecedetache.data.entity.PieceMouvement;
import sn.oas.facturation.features.piecedetache.data.enums.TypeMouvement;
import sn.oas.facturation.features.piecedetache.repository.PieceDetacheRepository;
import sn.oas.facturation.features.piecedetache.repository.PieceMouvementRepository;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.entity.User;
import sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService;
import sn.oas.facturation.shared.documentNumber.DocumentType;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;
import sn.oas.facturation.features.vehicule.repository.VehiculeRepository;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AvoirTTCServiceImpl implements AvoirTTCService {

    private final AvoirTTCRepository avoirTTCRepository;
    private final UserRepository userRepository;
    private final VehiculeRepository vehiculeRepository;
    private final PieceDetacheRepository pieceDetacheRepository;
    private final PieceMouvementRepository pieceMouvementRepository;
    private final MainDoeuvreRepository mainDoeuvreRepository;
    private final GarageRepository garageRepository;
    private final DocumentNumberGeneratorService documentNumberGeneratorService;
    private final sn.oas.facturation.features.pdfGenerator.service.HtmlToPdfService htmlToPdfService;
    private final sn.oas.facturation.features.fiscal.service.FiscalConfigurationService fiscalConfigurationService;

    private Agent getAgentConnecte() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getName() != null) {
            User user = userRepository.findByUsername(auth.getName())
                    .or(() -> userRepository.findByEmail(auth.getName()))
                    .orElse(null);
            return (user instanceof Agent) ? (Agent) user : null;
        }
        return null;
    }

    private Garage getGarageConnecte(Agent agent) {
        if (agent != null && agent.getGarage() != null) {
            return agent.getGarage();
        }
        org.springframework.web.context.request.ServletRequestAttributes attributes = 
                (org.springframework.web.context.request.ServletRequestAttributes) org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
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
        Client client = null;
        if (request.getClientId() != null) {
            client = (Client) userRepository.findById(request.getClientId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Client introuvable avec l'id : " + request.getClientId()));
        }

        Vehicule vehicule = null;
        if (request.getVehiculeId() != null) {
            vehicule = vehiculeRepository.findById(request.getVehiculeId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Véhicule introuvable avec l'id : " + request.getVehiculeId()));
            sn.oas.facturation.features.vehicule.service.VehiculeActivationPolicy.requireActive(vehicule);
        }

        Agent agent = getAgentConnecte();
        Garage garage = getGarageConnecte(agent);
        String numero = documentNumberGeneratorService.generateNextNumber(garage, DocumentType.AT);

        BigDecimal montantHT = BigDecimal.ZERO;
        List<LigneFacturationPiece> lignesPieces = new ArrayList<>();
        List<LigneFacturationMainDoeuvre> lignesMainDoeuvre = new ArrayList<>();

        AvoirTTC avoirTTC = AvoirTTC.builder()
                .numero(numero)
                .client(client)
                .vehicule(vehicule)
                .agent(agent)
                .garage(garage)
                .kilometrage(request.getKilometrage() != null ? request.getKilometrage() : 0.0)
                .remarque(request.getRemarque())
                .statut(StatutFacturation.ACCEPTE)
                .montantTotal(BigDecimal.ZERO)
                .montantHT(BigDecimal.ZERO)
                .montantTVA(BigDecimal.ZERO)
                .montantTimbre(BigDecimal.ZERO)
                .montantTTC(BigDecimal.ZERO)
                .build();

        if (request.getLignesPieces() != null) {
            for (LigneFacturationPieceRequest lpReq : request.getLignesPieces()) {
                PDP pdp = null;
                String designationPds = lpReq.getDesignationPds();
                boolean isCustom = Boolean.TRUE.equals(lpReq.getIsCustom()) || lpReq.getPieceId() == null;

                if (lpReq.getPieceId() != null) {
                    PieceDetache pd = pieceDetacheRepository.findById(lpReq.getPieceId()).map(GarageAccess::inCurrentGarage).orElse(null);
                    if (pd instanceof PDP p) {
                        pdp = p;
                        if (designationPds == null || designationPds.isBlank()) {
                            designationPds = pdp.getDesignation();
                        }
                    }
                }

                int quantite = lpReq.getQuantite() != null ? lpReq.getQuantite() : 1;
                int prix = lpReq.getPrix() != null ? lpReq.getPrix() : 0;

                LigneFacturationPiece lfp = LigneFacturationPiece.builder()
                        .facturation(avoirTTC)
                        .piece(pdp)
                        .isCustom(isCustom)
                        .designationPds(designationPds)
                        .quantite(quantite)
                        .prix(prix)
                        .build();

                lignesPieces.add(lfp);
                montantHT = montantHT.add(BigDecimal.valueOf((long) quantite * prix));

                // Mouvement de stock : Augmentation du stock magasin et stock réel (ENTRÉE)
                if (pdp != null) {
                    Double magasinAvant = pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0;
                    Double atelierAvant = pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0;

                    pdp.setStockMagasin(magasinAvant + quantite);
                    pdp.setQteReelle(pdp.getStockMagasin() + pdp.getStockAtelier());
                    pieceDetacheRepository.save(pdp);

                    pieceMouvementRepository.save(PieceMouvement.builder()
                            .type(TypeMouvement.ENTREE)
                            .quantite((double) quantite)
                            .stockMagasinAvant(magasinAvant)
                            .stockAtelierAvant(atelierAvant)
                            .stockMagasinApres(pdp.getStockMagasin())
                            .stockAtelierApres(pdp.getStockAtelier())
                            .stockReelApres(pdp.getQteReelle())
                            .prenom(agent != null ? agent.getFirstName() : "")
                            .nom(agent != null ? agent.getLastName() : "")
                            .numDocument(numero)
                            .typeDocument("Avoir TTC")
                            .numeroSerie(pdp.getReference())
                            .immatriculation(vehicule != null ? vehicule.getImmatriculation() : "")
                            .motif("Retour pièce Avoir " + numero)
                            .piece(pdp)
                            .agent(agent)
                            .garage(avoirTTC.getGarage())
                            .build());
                }
            }
        }

        if (request.getLignesMainDoeuvres() != null) {
            for (LigneFacturationMainDoeuvreRequest lmReq : request.getLignesMainDoeuvres()) {
                MainDoeuvre md = null;
                if (lmReq.getMainDoeuvreId() != null) {
                    md = mainDoeuvreRepository.findById(lmReq.getMainDoeuvreId()).orElse(null);
                }

                int nbreHeure = lmReq.getNbreHeure() != null ? lmReq.getNbreHeure() : 1;
                int tarifHoraire = lmReq.getTarifHoraire() != null ? lmReq.getTarifHoraire()
                        : (md != null && md.getPrix() != null ? md.getPrix().intValue() : 0);

                LigneFacturationMainDoeuvre lfm = LigneFacturationMainDoeuvre.builder()
                        .facturation(avoirTTC)
                        .mainDoeuvre(md)
                        .nbreHeure(nbreHeure)
                        .tarifHoraire(tarifHoraire)
                        .build();

                lignesMainDoeuvre.add(lfm);
                montantHT = montantHT.add(BigDecimal.valueOf((long) nbreHeure * tarifHoraire));
            }
        }

        boolean appliquerTVA = Boolean.TRUE.equals(request.getAppliquerTVA());
        BigDecimal montantTVA = BigDecimal.ZERO;
        if (appliquerTVA) {
            montantTVA = fiscalConfigurationService.calculateRate(montantHT, fiscalConfigurationService.getCurrent().getTvaRate());
        }

        BigDecimal montantTimbre = BigDecimal.ZERO;
        BigDecimal montantTTC = montantHT.add(montantTVA);

        avoirTTC.setMontantHT(montantHT);
        avoirTTC.setTvaApplicable(appliquerTVA);
        avoirTTC.setMontantTVA(montantTVA);
        avoirTTC.setMontantTimbre(montantTimbre);
        avoirTTC.setMontantTTC(montantTTC);
        avoirTTC.setMontantTotal(montantTTC);
        avoirTTC.setLignesFacturationPieces(lignesPieces);
        avoirTTC.setLignesFacturationMainDoeuvres(lignesMainDoeuvre);

        return avoirTTCRepository.save(avoirTTC);
    }

    @Override
    @Transactional(readOnly = true)
    public AvoirTTC getById(Long id) {
        return avoirTTCRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new sn.oas.facturation.shared.exception.ResourceNotFoundException("Avoir TTC non trouvé avec l'id : " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<AvoirTTC> getAll(int page, int size) {
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(page, size, org.springframework.data.domain.Sort.by("id").descending());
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
    public org.springframework.data.domain.Page<AvoirTTC> search(String keyword, int page, int size) {
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(page, size, org.springframework.data.domain.Sort.by("id").descending());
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
        if (!avoirTTCRepository.existsById(id)) {
            throw new sn.oas.facturation.shared.exception.ResourceNotFoundException("Avoir TTC non trouvé avec l'id : " + id);
        }
        getById(id);
        avoirTTCRepository.deleteById(id);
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

        Vehicule templateVehicle = a.getVehicule() != null ? a.getVehicule()
                : a.getOrdreReparation() != null ? a.getOrdreReparation().getVehicule() : null;
        Client templateClient = a.getClient() != null ? a.getClient()
                : a.getOrdreReparation() != null ? (a.getOrdreReparation().getClient() != null ? a.getOrdreReparation().getClient()
                : a.getOrdreReparation().getVehicule() != null ? a.getOrdreReparation().getVehicule().getClient() : null) : null;
        byte[] configured = htmlToPdfService.genererTemplatePdfSiConfigure("AVOIR_TTC", layout, java.util.Map.of(
                "numero", templateValue(a.getNumero()), "date", templateValue(a.getDateCreation()),
                "clientNom", templateClient == null ? "" : templateValue(templateClient.getFirstName() + " " + templateClient.getLastName()),
                "immatriculation", templateVehicle == null ? "" : templateValue(templateVehicle.getImmatriculation()),
                "marque", templateVehicle == null ? "" : templateValue(templateVehicle.getMarque()), "modele", templateVehicle == null ? "" : templateValue(templateVehicle.getModele()),
                "montantHT", templateValue(a.getMontantHT()), "montantTTC", templateValue(a.getMontantTTC()), "montantTotal", templateValue(a.getMontantTotal()),
                "remarque", templateValue(a.getRemarque())));
        if (configured != null) return configured;

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        Document document = withHeader
                ? new Document(com.lowagie.text.PageSize.A4, 34, 34, 105, 78)
                : new Document(com.lowagie.text.PageSize.A4, 40, 40, 40, 40);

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
            document.add(new Paragraph("Date : " + a.getDateCreation(), fontTexte));
            if (a.getAgent() != null) {
                document.add(new Paragraph("Agent : " + a.getAgent().getFirstName() + " " + a.getAgent().getLastName(),
                        fontTexte));
            }

            Client client = a.getClient();
            if (client == null && a.getOrdreReparation() != null) {
                client = a.getOrdreReparation().getClient() != null ? a.getOrdreReparation().getClient()
                        : a.getOrdreReparation().getVehicule() != null ? a.getOrdreReparation().getVehicule().getClient() : null;
            }

            Vehicule v = a.getVehicule();
            if (v == null && a.getOrdreReparation() != null) {
                v = a.getOrdreReparation().getVehicule();
            }

            if (client != null) {
                document.add(
                        new Paragraph("Client : " + client.getFirstName() + " " + client.getLastName(), fontTexte));
            }
            if (v != null) {
                document.add(new Paragraph("Véhicule : " + (v.getMarque() != null ? v.getMarque() : "") + " "
                        + (v.getModele() != null ? v.getModele() : "") + " (Immat: " + v.getImmatriculation() + ")",
                        fontTexte));
            }

            document.add(new Paragraph("Kilométrage : " + a.getKilometrage(), fontTexte));
            if (a.getBonDeCommande() != null) {
                document.add(new Paragraph("Réf. Bon de Commande : " + a.getBonDeCommande().getNumero(), fontTexte));
            }
            document.add(new Paragraph("Remarque : " + (a.getRemarque() != null ? a.getRemarque() : ""), fontTexte));

            document.add(new Paragraph(" "));

            if (a.getLignesFacturationPieces() != null && !a.getLignesFacturationPieces().isEmpty()) {
                document.add(new Paragraph("Pièces :", fontSousTitre));
                document.add(new Paragraph(" "));

                PdfPTable tablePieces = new PdfPTable(4);
                tablePieces.setWidthPercentage(100);
                tablePieces.setWidths(new float[] { 4f, 2f, 2f, 2f });

                String[] headersPieces = { "Désignation", "Quantité", "Prix Unitaire", "Total" };
                for (String header : headersPieces) {
                    PdfPCell cell = new PdfPCell(new Phrase(header, fontHeader));
                    cell.setBackgroundColor(Color.DARK_GRAY);
                    cell.setPadding(5);
                    tablePieces.addCell(cell);
                }

                for (LigneFacturationPiece ligne : sn.oas.facturation.shared.OrdreAffichageLignes.plusRecentesEnPremier(
                        a.getLignesFacturationPieces(), LigneFacturationPiece::getId)) {
                    String ref = ligne.getPiece() != null ? ligne.getPiece().getDesignation()
                            : (ligne.getDesignationPds() != null ? ligne.getDesignationPds() : "N/A");
                    tablePieces.addCell(new Phrase(ref, fontTexte));
                    tablePieces.addCell(new Phrase(String.valueOf(ligne.getQuantite()), fontTexte));
                    tablePieces.addCell(new Phrase(String.valueOf(ligne.getPrix()), fontTexte));
                    tablePieces.addCell(new Phrase(String.valueOf(ligne.getQuantite() * ligne.getPrix()), fontTexte));
                }
                document.add(tablePieces);
                document.add(new Paragraph(" "));
            }

            if (a.getLignesFacturationMainDoeuvres() != null && !a.getLignesFacturationMainDoeuvres().isEmpty()) {
                document.add(new Paragraph("Main d'Œuvre :", fontSousTitre));
                document.add(new Paragraph(" "));

                PdfPTable tableMo = new PdfPTable(4);
                tableMo.setWidthPercentage(100);
                tableMo.setWidths(new float[] { 4f, 2f, 2f, 2f });

                String[] headersMo = { "Catégorie", "Heures", "Tarif Horaire", "Total" };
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
                    tableMo.addCell(new Phrase(cat, fontTexte));
                    tableMo.addCell(new Phrase(String.valueOf(ligne.getNbreHeure()), fontTexte));
                    tableMo.addCell(new Phrase(String.valueOf(ligne.getTarifHoraire()), fontTexte));
                    tableMo.addCell(
                            new Phrase(String.valueOf(ligne.getNbreHeure() * ligne.getTarifHoraire()), fontTexte));
                }
                document.add(tableMo);
                document.add(new Paragraph(" "));
            }

            document.add(new Paragraph("Montant HT : " + a.getMontantHT(), fontSousTitre));
            document.add(new Paragraph("TVA : " + (Boolean.FALSE.equals(a.getTvaApplicable()) ? "Non appliquée" : a.getMontantTVA()), fontTexte));
            document.add(new Paragraph("Timbre : " + a.getMontantTimbre(), fontTexte));

            Paragraph totalTTC = new Paragraph("Montant Total TTC : " + a.getMontantTTC(), fontTitre);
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

    private String templateValue(Object value) { return value == null ? "" : value.toString(); }
}
