package sn.oas.facturation.features.avoirHT.service;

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
import sn.oas.facturation.features.avoirHT.data.entity.AvoirHT;
import sn.oas.facturation.features.avoirHT.dto.request.AvoirHTCreateRequest;
import sn.oas.facturation.features.avoirHT.repository.AvoirHTRepository;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationMainDoeuvre;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationPiece;
import sn.oas.facturation.features.facturation.data.enums.StatutFacturation;
import sn.oas.facturation.features.facturation.dto.AvoirUpdateRequest;
import sn.oas.facturation.features.facturation.dto.DocumentRetournableResponseDto;
import sn.oas.facturation.features.facturation.service.AvoirRetourSupport;
import sn.oas.facturation.features.facture.data.enums.StatutPaiement;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.repository.GarageRepository;
import sn.oas.facturation.features.noteDePrix.data.entity.NoteDePrix;
import sn.oas.facturation.features.noteDePrix.repository.NoteDePrixRepository;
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
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class AvoirHTServiceImpl implements AvoirHTService {

    private final AvoirHTRepository avoirHTRepository;
    private final NoteDePrixRepository noteDePrixRepository;
    private final UserRepository userRepository;
    private final GarageRepository garageRepository;
    private final DocumentNumberGeneratorService documentNumberGeneratorService;
    private final HtmlToPdfService htmlToPdfService;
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
    public AvoirHT create(AvoirHTCreateRequest request) {
        if (request == null || request.getNoteDePrixId() == null) {
            throw new BadRequestException("L'identifiant de la note de prix d'origine est obligatoire pour créer un avoir HT.");
        }

        NoteDePrix note = noteDePrixRepository.findByIdForPaiement(request.getNoteDePrixId()).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Note de prix introuvable avec l'id : " + request.getNoteDePrixId()));
        if (note.getStatut() == StatutFacturation.ANNULEE) {
            throw new BadRequestException("Impossible de créer un avoir sur une note de prix annulée.");
        }

        Agent agent = getAgentConnecte();
        Garage garage = note.getGarage() != null ? note.getGarage() : getGarageConnecte(agent);
        Client client = avoirRetourSupport.resolveClient(note);
        Vehicule vehicule = avoirRetourSupport.resolveVehicule(note);
        Double kilometrage = request.getKilometrage() != null
                ? request.getKilometrage()
                : (note.getKilometrage() != null ? note.getKilometrage() : 0.0);

        String numero = documentNumberGeneratorService.generateNextNumber(garage, DocumentType.AH);
        List<AvoirHT> avoirsExistants = avoirHTRepository.findByNoteDePrixIdOrderByDateCreationDesc(note.getId());

        AvoirHT avoirHT = AvoirHT.builder()
                .numero(numero)
                .noteDePrix(note)
                .client(client)
                .vehicule(vehicule)
                .ordreReparation(note.getOrdreReparation())
                .bonDeCommande(note.getBonDeCommande())
                .agent(agent)
                .garage(garage)
                .kilometrage(kilometrage)
                .remarque(request.getRemarque())
                .statut(StatutFacturation.ACCEPTE)
                .montantTotal(BigDecimal.ZERO)
                .montantHT(BigDecimal.ZERO)
                .build();

        var lignesCalculees = avoirRetourSupport.preparerEtAppliquerLignesRetour(
                note,
                avoirHT,
                "Avoir HT",
                agent,
                vehicule,
                avoirsExistants,
                request.getLignesPieces(),
                request.getLignesMainDoeuvres());

        BigDecimal montantHT = lignesCalculees.piecesNet().add(lignesCalculees.mainDoeuvreNet());
        avoirHT.setMontantHT(montantHT);
        avoirHT.setMontantTotal(montantHT);
        avoirHT.setLignesFacturationPieces(lignesCalculees.lignesPieces());
        avoirHT.setLignesFacturationMainDoeuvres(lignesCalculees.lignesMainDoeuvres());

        AvoirHT saved = avoirHTRepository.saveAndFlush(avoirHT);
        recalculerResteEtStatutNote(note);
        if (client != null) {
            avoirRetourSupport.synchroniserRecuEnCours(client.getId());
        }
        return saved;
    }

    @Override
    @Transactional
    public AvoirHT update(Long id, AvoirUpdateRequest request) {
        if (request == null) {
            throw new BadRequestException("Le contenu de la modification de l'avoir HT est obligatoire.");
        }
        AvoirHT avoir = avoirHTRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Avoir HT non trouvé avec l'id : " + id));
        if (avoir.getStatut() == StatutFacturation.ANNULEE) {
            throw new BadRequestException("Impossible de modifier un avoir annulé.");
        }
        if (avoir.getNoteDePrix() == null) {
            throw new BadRequestException("L'avoir " + avoir.getNumero() + " n'est rattaché à aucune note de prix.");
        }
        NoteDePrix note = noteDePrixRepository.findByIdForPaiement(avoir.getNoteDePrix().getId()).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Note de prix introuvable avec l'id : " + avoir.getNoteDePrix().getId()));
        if (note.getDateValidation() != null) {
            throw new BadRequestException("Impossible de modifier un avoir rattaché à une note de prix déjà validée ("
                    + note.getNumero() + ").");
        }

        List<AvoirHT> autresAvoirs = avoirHTRepository.findByNoteDePrixIdOrderByDateCreationDesc(note.getId())
                .stream().filter(a -> !a.getId().equals(avoir.getId())).toList();

        var lignesCalculees = avoirRetourSupport.modifierLignesRetour(
                note, avoir, "Avoir HT", getAgentConnecte(), autresAvoirs,
                request.getLignesPieces(), request.getLignesMainDoeuvres());

        BigDecimal montantHT = lignesCalculees.piecesNet().add(lignesCalculees.mainDoeuvreNet());
        avoir.setMontantHT(montantHT);
        avoir.setMontantTotal(montantHT);
        if (request.getKilometrage() != null) avoir.setKilometrage(request.getKilometrage());
        if (request.getRemarque() != null) avoir.setRemarque(request.getRemarque());

        AvoirHT saved = avoirHTRepository.saveAndFlush(avoir);
        recalculerResteEtStatutNote(note);
        Client client = avoirRetourSupport.resolveClient(note);
        if (client != null) {
            avoirRetourSupport.synchroniserRecuEnCours(client.getId());
        }
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvoirHT> getByNoteDePrixId(Long noteDePrixId) {
        noteDePrixRepository.findById(noteDePrixId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Note de prix introuvable avec l'id : " + noteDePrixId));
        return avoirHTRepository.findByNoteDePrixIdOrderByDateCreationDesc(noteDePrixId);
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentRetournableResponseDto getLignesRetournables(Long noteDePrixId) {
        return getLignesRetournables(noteDePrixId, null);
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentRetournableResponseDto getLignesRetournables(Long noteDePrixId, Long exclureAvoirId) {
        NoteDePrix note = noteDePrixRepository.findById(noteDePrixId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Note de prix introuvable avec l'id : " + noteDePrixId));
        // En modification, l'avoir édité est exclu : ses quantités redeviennent disponibles.
        List<AvoirHT> avoirs = avoirHTRepository.findByNoteDePrixIdOrderByDateCreationDesc(noteDePrixId).stream()
                .filter(a -> exclureAvoirId == null || !exclureAvoirId.equals(a.getId()))
                .toList();

        BigDecimal paye = avoirRetourSupport.nz(note.getMontantPaye());
        BigDecimal reste = DocumentRecuDto.reste(note.getResteAPayer(), note.getMontantTotal(), paye);

        return avoirRetourSupport.construireRetournables(
                note,
                "NOTE_DE_PRIX",
                note.getMontantHT(),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                null,
                paye,
                reste,
                false,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                avoirs);
    }

    @Override
    @Transactional(readOnly = true)
    public AvoirHT getById(Long id) {
        return avoirHTRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new sn.oas.facturation.shared.exception.ResourceNotFoundException("Avoir HT non trouvé avec l'id : " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AvoirHT> getAll(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("id").descending());
        return avoirHTRepository.findAll(pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvoirHT> getAll() {
        return avoirHTRepository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvoirHT> search(String keyword) {
        return avoirHTRepository.searchAvoirsHT(keyword);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AvoirHT> search(String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("id").descending());
        return avoirHTRepository.searchAvoirsHT(keyword, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvoirHT> getRecentAvoirs() {
        return avoirHTRepository.findTop5ByOrderByDateCreationDesc();
    }

    @Override
    @Transactional
    public void delete(Long id) {
        AvoirHT avoir = avoirHTRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Avoir HT non trouvé avec l'id : " + id));

        NoteDePrix note = avoir.getNoteDePrix() != null
                ? noteDePrixRepository.findByIdForPaiement(avoir.getNoteDePrix().getId()).map(GarageAccess::inCurrentGarage).orElse(null)
                : null;
        if (note != null && note.getDateValidation() != null) {
            throw new BadRequestException("Impossible de supprimer un avoir rattaché à une note de prix déjà validée ("
                    + note.getNumero() + ").");
        }

        avoirRetourSupport.annulerEntreesStockAvoir(avoir, "Avoir HT", getAgentConnecte());
        avoirHTRepository.delete(avoir);
        avoirHTRepository.flush();

        if (note != null) {
            recalculerResteEtStatutNote(note);
            Client client = avoirRetourSupport.resolveClient(note);
            if (client != null) {
                avoirRetourSupport.synchroniserRecuEnCours(client.getId());
            }
        }
    }

    private void recalculerResteEtStatutNote(NoteDePrix note) {
        BigDecimal totalNote = avoirRetourSupport.nz(note.getMontantTotal());
        BigDecimal totalPaye = avoirRetourSupport.nz(note.getMontantPaye());
        BigDecimal totalAvoirs = avoirRetourSupport.nz(avoirHTRepository.sumMontantTotalByNoteDePrixId(note.getId()));
        BigDecimal nouveauReste = totalNote.subtract(totalPaye).subtract(totalAvoirs).max(BigDecimal.ZERO);

        note.setResteAPayer(nouveauReste);
        if (nouveauReste.compareTo(BigDecimal.ZERO) == 0) {
            // Passe en statut A_VALIDER (statutPaiement = PAYE avec dateValidation = null) ;
            // la validation finale reste exclusivement déclenchée par l'utilisateur.
            note.setStatutPaiement(StatutPaiement.PAYE);
        } else {
            note.setStatutPaiement(totalPaye.signum() > 0 ? StatutPaiement.PARTIEL : StatutPaiement.NON_PAYE);
            note.setDateValidation(null);
        }
        noteDePrixRepository.save(note);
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
        AvoirHT a = avoirHTRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new sn.oas.facturation.shared.exception.ResourceNotFoundException("Avoir HT non trouvé avec l'id : " + id));

        Vehicule templateVehicle = avoirRetourSupport.resolveVehicule(a);
        Client templateClient = avoirRetourSupport.resolveClient(a);
        String noteNum = a.getNoteDePrix() != null ? templateValue(a.getNoteDePrix().getNumero()) : "";

        byte[] configured = htmlToPdfService.genererTemplatePdfSiConfigure("AVOIR_HT", layout, Map.of(
                "numero", templateValue(a.getNumero()),
                "noteDePrixNumero", noteNum,
                "date", templateValue(a.getDateCreation()),
                "clientNom", templateClient == null ? "" : templateValue(templateClient.getFirstName() + " " + templateClient.getLastName()),
                "immatriculation", templateVehicle == null ? "" : templateValue(templateVehicle.getImmatriculation()),
                "marque", templateVehicle == null ? "" : templateValue(templateVehicle.getMarque()),
                "modele", templateVehicle == null ? "" : templateValue(templateVehicle.getModele()),
                "montantHT", templateValue(a.getMontantHT()),
                "montantTotal", templateValue(a.getMontantTotal()),
                "remarque", templateValue(a.getRemarque())));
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

            Paragraph titre = new Paragraph("AVOIR HT", fontTitre);
            titre.setAlignment(Element.ALIGN_CENTER);
            titre.setSpacingAfter(20);
            document.add(titre);

            document.add(new Paragraph("N° : " + a.getNumero(), fontSousTitre));
            if (a.getNoteDePrix() != null) {
                document.add(new Paragraph("Réf. Note de prix : " + a.getNoteDePrix().getNumero(), fontSousTitre));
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

            Paragraph totalHT = new Paragraph("Montant Total HT : " + a.getMontantHT(), fontTitre);
            totalHT.setSpacingBefore(10);
            totalHT.setAlignment(Element.ALIGN_RIGHT);
            document.add(totalHT);

        } catch (Exception e) {
            log.error("Erreur lors de la génération du PDF de l'avoir HT", e);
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
