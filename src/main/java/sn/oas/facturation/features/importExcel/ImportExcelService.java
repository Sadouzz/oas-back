package sn.oas.facturation.features.importExcel;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import sn.oas.facturation.features.categorie_pieces.repository.CategorieRepository;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.client.data.enums.TypeClient;
import sn.oas.facturation.features.client.dto.ClientCreateRequest;
import sn.oas.facturation.features.client.repository.ClientRepository;
import sn.oas.facturation.features.client.service.ClientService;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.piecedetache.data.enums.TypePiece;
import sn.oas.facturation.features.piecedetache.dto.PieceDetacheRequest;
import sn.oas.facturation.features.piecedetache.service.PieceDetacheService;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.vehicule.dto.VehiculeRequest;
import sn.oas.facturation.features.vehicule.service.VehiculeService;
import sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService;
import sn.oas.facturation.shared.exception.BadRequestException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.time.Year;
import java.util.*;

/**
 * Modèles Excel et import des clients, véhicules et pièces.
 * Chaque ligne est créée dans sa propre transaction via les services métier existants
 * (mêmes règles que la création manuelle) : une ligne en erreur n'annule pas les autres.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImportExcelService {

    static final String FEUILLE_DONNEES = "Données";
    static final String FEUILLE_INSTRUCTIONS = "Instructions";
    private static final int MAX_LIGNES = 5000;
    private static final long MAX_FICHIER_OCTETS = 10L * 1024 * 1024;
    private static final int LIGNES_FORMATEES = 1000;

    private final PlatformTransactionManager transactionManager;
    private final ClientService clientService;
    private final ClientRepository clientRepository;
    private final UserRepository userRepository;
    private final VehiculeService vehiculeService;
    private final PieceDetacheService pieceDetacheService;
    private final CategorieRepository categorieRepository;
    private final DocumentNumberGeneratorService documentNumberGeneratorService;

    // ───────────────────────────── Modèle ─────────────────────────────

    public byte[] genererModele(ImportType type) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            List<ImportType.Colonne> colonnes = type.colonnes();
            DataFormat format = wb.createDataFormat();

            Font policeEntete = wb.createFont();
            policeEntete.setBold(true);
            policeEntete.setColor(IndexedColors.WHITE.getIndex());

            CellStyle styleObligatoire = wb.createCellStyle();
            styleObligatoire.setFont(policeEntete);
            styleObligatoire.setFillForegroundColor(IndexedColors.RED.getIndex());
            styleObligatoire.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            styleObligatoire.setAlignment(HorizontalAlignment.CENTER);
            styleObligatoire.setVerticalAlignment(VerticalAlignment.CENTER);

            CellStyle styleFacultatif = wb.createCellStyle();
            styleFacultatif.cloneStyleFrom(styleObligatoire);
            styleFacultatif.setFillForegroundColor(IndexedColors.GREY_50_PERCENT.getIndex());

            // Colonnes en texte : conserve le « + » des téléphones et les zéros de tête.
            CellStyle styleTexte = wb.createCellStyle();
            styleTexte.setDataFormat(format.getFormat("@"));

            // 1. Feuille de saisie
            Sheet donnees = wb.createSheet(FEUILLE_DONNEES);
            Row entete = donnees.createRow(0);
            entete.setHeightInPoints(22);
            for (int i = 0; i < colonnes.size(); i++) {
                ImportType.Colonne col = colonnes.get(i);
                Cell cell = entete.createCell(i);
                cell.setCellValue(col.entete());
                cell.setCellStyle(col.obligatoire() ? styleObligatoire : styleFacultatif);
                donnees.setColumnWidth(i, Math.max(16, col.libelle().length() + 6) * 256);
                if (estColonneTexte(col.cle())) {
                    donnees.setDefaultColumnStyle(i, styleTexte);
                }
            }
            donnees.createFreezePane(0, 1);
            ajouterListesDeroulantes(donnees, type);

            // 2. Feuille d'instructions
            Sheet instructions = wb.createSheet(FEUILLE_INSTRUCTIONS);
            CellStyle styleTitre = wb.createCellStyle();
            Font policeTitre = wb.createFont();
            policeTitre.setBold(true);
            policeTitre.setFontHeightInPoints((short) 13);
            styleTitre.setFont(policeTitre);
            CellStyle styleWrap = wb.createCellStyle();
            styleWrap.setWrapText(true);
            styleWrap.setVerticalAlignment(VerticalAlignment.TOP);

            int r = 0;
            Cell titre = instructions.createRow(r++).createCell(0);
            titre.setCellValue("Import des " + type.libelle().toLowerCase(Locale.ROOT) + " — mode d'emploi");
            titre.setCellStyle(styleTitre);
            for (String ligne : List.of(
                    "1. Remplissez la feuille « " + FEUILLE_DONNEES + " » à partir de la ligne 2 (une ligne = une fiche).",
                    "2. Les colonnes en rouge marquées * sont obligatoires ; les grises sont facultatives.",
                    "3. Ne renommez pas les en-têtes. L'ordre des colonnes peut changer.",
                    "4. Maximum " + MAX_LIGNES + " lignes par fichier. Les lignes vides sont ignorées.",
                    "5. Les lignes valides sont créées ; les lignes en erreur sont listées avec leur motif après l'import.")) {
                instructions.createRow(r++).createCell(0).setCellValue(ligne);
            }
            r++;
            Row enteteInstr = instructions.createRow(r++);
            String[] titres = {"Colonne", "Obligatoire", "Description", "Exemple"};
            for (int i = 0; i < titres.length; i++) {
                Cell c = enteteInstr.createCell(i);
                c.setCellValue(titres[i]);
                c.setCellStyle(styleFacultatif);
            }
            for (ImportType.Colonne col : colonnes) {
                Row row = instructions.createRow(r++);
                row.createCell(0).setCellValue(col.libelle());
                row.createCell(1).setCellValue(col.obligatoire() ? "Oui" : "Non");
                Cell desc = row.createCell(2);
                desc.setCellValue(col.description());
                desc.setCellStyle(styleWrap);
                row.createCell(3).setCellValue(col.exemple());
            }
            instructions.setColumnWidth(0, 24 * 256);
            instructions.setColumnWidth(1, 13 * 256);
            instructions.setColumnWidth(2, 70 * 256);
            instructions.setColumnWidth(3, 26 * 256);

            wb.setActiveSheet(0);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de générer le modèle Excel.", e);
        }
    }

    private static boolean estColonneTexte(String cle) {
        return switch (cle) {
            case "telephone", "telephoneEntreprise", "client", "ninea", "reference", "numeroChassis", "immatriculation" -> true;
            default -> false;
        };
    }

    private void ajouterListesDeroulantes(Sheet sheet, ImportType type) {
        Map<String, String[]> listes = switch (type) {
            case CLIENTS -> Map.of("typeClient", new String[]{"PARTICULIER", "ENTREPRISE"});
            case PIECES -> Map.of("type", new String[]{"PDP", "PDG", "PDS"});
            case VEHICULES -> Map.of();
        };
        DataValidationHelper helper = sheet.getDataValidationHelper();
        List<ImportType.Colonne> colonnes = type.colonnes();
        for (int i = 0; i < colonnes.size(); i++) {
            String[] valeurs = listes.get(colonnes.get(i).cle());
            if (valeurs == null) continue;
            DataValidation dv = helper.createValidation(
                    helper.createExplicitListConstraint(valeurs),
                    new CellRangeAddressList(1, LIGNES_FORMATEES, i, i));
            dv.setShowErrorBox(true);
            dv.createErrorBox("Valeur invalide", "Choisissez une valeur dans la liste : " + String.join(", ", valeurs));
            sheet.addValidationData(dv);
        }
    }

    // ───────────────────────────── Import ─────────────────────────────

    public ImportResultDto importer(ImportType type, MultipartFile fichier) {
        if (fichier == null || fichier.isEmpty()) {
            throw new BadRequestException("Aucun fichier reçu.");
        }
        if (fichier.getSize() > MAX_FICHIER_OCTETS) {
            throw new BadRequestException("Le fichier dépasse la taille maximale autorisée (10 Mo).");
        }
        String nom = Optional.ofNullable(fichier.getOriginalFilename()).orElse("").toLowerCase(Locale.ROOT);
        if (!nom.endsWith(".xlsx")) {
            throw new BadRequestException("Le fichier doit être au format Excel .xlsx (utilisez le modèle fourni).");
        }

        List<LigneLue> lignes;
        try (InputStream in = fichier.getInputStream(); Workbook wb = WorkbookFactory.create(in)) {
            lignes = lireLignes(wb, type);
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Import {} : lecture du fichier impossible : {}", type, e.getMessage());
            throw new BadRequestException("Impossible de lire le fichier Excel. Vérifiez qu'il s'agit bien d'un fichier .xlsx valide.");
        }

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        List<ImportResultDto.LigneErreur> erreurs = new ArrayList<>();
        int crees = 0;
        for (LigneLue ligne : lignes) {
            try {
                tx.executeWithoutResult(status -> creer(type, ligne.valeurs()));
                crees++;
            } catch (DataIntegrityViolationException e) {
                erreurs.add(new ImportResultDto.LigneErreur(ligne.numero(),
                        "Donnée déjà existante ou invalide (doublon probable)."));
            } catch (RuntimeException e) {
                String msg = e.getMessage() != null && !e.getMessage().isBlank() ? e.getMessage() : "Ligne invalide.";
                erreurs.add(new ImportResultDto.LigneErreur(ligne.numero(), msg));
            }
        }
        return new ImportResultDto(type.slug(), lignes.size(), crees, erreurs.size(), erreurs);
    }

    record LigneLue(int numero, Map<String, String> valeurs) {
    }

    private List<LigneLue> lireLignes(Workbook wb, ImportType type) {
        Sheet sheet = wb.getSheet(FEUILLE_DONNEES);
        if (sheet == null) sheet = wb.getSheetAt(0);
        Row entete = sheet.getRow(sheet.getFirstRowNum());
        if (entete == null) {
            throw new BadRequestException("Le fichier est vide : la ligne d'en-tête est introuvable.");
        }
        DataFormatter formatter = new DataFormatter(Locale.FRANCE);

        // Associe chaque colonne attendue à son index, d'après l'en-tête (ordre libre).
        Map<String, Integer> index = new HashMap<>();
        Map<String, ImportType.Colonne> parLibelle = new HashMap<>();
        for (ImportType.Colonne col : type.colonnes()) parLibelle.put(normaliser(col.libelle()), col);
        for (Cell cell : entete) {
            ImportType.Colonne col = parLibelle.get(normaliser(formatter.formatCellValue(cell).replace("*", "")));
            if (col != null) index.putIfAbsent(col.cle(), cell.getColumnIndex());
        }
        List<String> manquantes = type.colonnes().stream()
                .filter(c -> c.obligatoire() && !index.containsKey(c.cle()))
                .map(ImportType.Colonne::libelle).toList();
        if (!manquantes.isEmpty()) {
            throw new BadRequestException("Colonnes obligatoires absentes : " + String.join(", ", manquantes)
                    + ". Utilisez le modèle fourni sans renommer les en-têtes.");
        }

        List<LigneLue> lignes = new ArrayList<>();
        for (int r = entete.getRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            Map<String, String> valeurs = new HashMap<>();
            boolean vide = true;
            for (Map.Entry<String, Integer> e : index.entrySet()) {
                Cell cell = row.getCell(e.getValue());
                String v = cell == null ? "" : formatter.formatCellValue(cell).trim();
                if (!v.isEmpty()) vide = false;
                valeurs.put(e.getKey(), v);
            }
            if (vide) continue;
            if (lignes.size() >= MAX_LIGNES) {
                throw new BadRequestException("Le fichier contient plus de " + MAX_LIGNES + " lignes. Découpez-le en plusieurs fichiers.");
            }
            lignes.add(new LigneLue(r + 1, valeurs));
        }
        if (lignes.isEmpty()) {
            throw new BadRequestException("Aucune ligne à importer dans la feuille « " + sheet.getSheetName() + " ».");
        }
        return lignes;
    }

    private void creer(ImportType type, Map<String, String> v) {
        switch (type) {
            case CLIENTS -> creerClient(v);
            case VEHICULES -> creerVehicule(v);
            case PIECES -> creerPiece(v);
        }
    }

    private void creerClient(Map<String, String> v) {
        String prenom = requis(v, "prenom", "Prénom");
        String nom = requis(v, "nom", "Nom");
        String telephone = nettoyerTelephone(requis(v, "telephone", "Téléphone"));
        verifierTelephone(telephone, "Téléphone");
        String email = vide(v.get("email")) ? null : v.get("email").trim();
        if (email != null && !email.contains("@")) {
            throw new BadRequestException("Email invalide : " + email);
        }
        TypeClient typeClient = TypeClient.PARTICULIER;
        if (!vide(v.get("typeClient"))) {
            try {
                typeClient = TypeClient.valueOf(normaliser(v.get("typeClient")).toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("Type client invalide : « " + v.get("typeClient") + " » (PARTICULIER ou ENTREPRISE).");
            }
        }
        String telEntreprise = vide(v.get("telephoneEntreprise")) ? null : nettoyerTelephone(v.get("telephoneEntreprise"));
        if (telEntreprise != null) verifierTelephone(telEntreprise, "Téléphone entreprise");

        if (userRepository.existsByPhone(telephone)) {
            throw new BadRequestException("Un compte existe déjà avec le téléphone " + telephone + ".");
        }
        if (email != null && (userRepository.existsByEmail(email) || userRepository.existsByUsername(email))) {
            throw new BadRequestException("Un compte existe déjà avec l'email " + email + ".");
        }
        if (email == null && userRepository.existsByUsername(telephone)) {
            throw new BadRequestException("Un compte existe déjà avec l'identifiant " + telephone + ".");
        }

        clientService.createClient(new ClientCreateRequest(
                prenom, nom, telephone, email, null,
                texte(v.get("adresse")), typeClient,
                texte(v.get("raisonSociale")), texte(v.get("ninea")),
                texte(v.get("emailEntreprise")), telEntreprise, texte(v.get("adresseEntreprise"))));
    }

    private void creerVehicule(Map<String, String> v) {
        String immat = requis(v, "immatriculation", "Immatriculation").toUpperCase(Locale.ROOT);
        String marque = requis(v, "marque", "Marque");
        String modele = requis(v, "modele", "Modèle");
        Integer annee = entier(v.get("annee"), "Année");
        if (annee != null && (annee < 1886 || annee > Year.now().getValue() + 1)) {
            throw new BadRequestException("Année invalide : " + annee + ".");
        }
        Double km = decimal(v.get("kilometrage"), "Kilométrage");
        if (km != null && km < 0) throw new BadRequestException("Le kilométrage doit être positif.");
        Client client = trouverClient(requis(v, "client", "Client"));

        vehiculeService.createVehicule(new VehiculeRequest(
                immat, annee, modele, marque, km, texte(v.get("numeroChassis")), client.getId()));
    }

    private void creerPiece(Map<String, String> v) {
        TypePiece type;
        String typeBrut = requis(v, "type", "Type");
        try {
            type = TypePiece.valueOf(typeBrut.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Type de pièce invalide : « " + typeBrut + " » (PDP, PDG ou PDS).");
        }
        String reference = requis(v, "reference", "Référence");
        String designation = requis(v, "designation", "Désignation");
        String categorie = requis(v, "categorie", "Catégorie");
        if (!categorieExiste(categorie)) {
            throw new BadRequestException("Catégorie inconnue : « " + categorie + " ». Créez-la d'abord dans les catégories de pièces.");
        }
        Double stock = decimal(v.get("stockMagasin"), "Stock magasin");
        Double prix = decimal(v.get("prixUnitaire"), "Prix unitaire");
        if (type == TypePiece.PDP && (stock == null || prix == null)) {
            throw new BadRequestException("Le stock magasin et le prix unitaire sont obligatoires pour une PDP.");
        }
        if (stock != null && (stock < 0 || stock != Math.floor(stock))) {
            throw new BadRequestException("Le stock magasin doit être un entier positif.");
        }

        pieceDetacheService.create(new PieceDetacheRequest(
                type, reference, designation, categorie, null, texte(v.get("depot")),
                stock == null ? null : stock.intValue(), prix,
                decimal(v.get("prixGros"), "Prix de gros"),
                decimal(v.get("pourcentage"), "Pourcentage"),
                decimal(v.get("seuilMinimum"), "Seuil minimum")));
    }

    private boolean categorieExiste(String nom) {
        Garage garage = documentNumberGeneratorService.getCurrentGarage();
        if (garage != null && garage.getId() != null
                && categorieRepository.findFirstByGarageIdAndNomIgnoreCase(garage.getId(), nom.trim()).isPresent()) {
            return true;
        }
        return categorieRepository.findFirstByNomIgnoreCase(nom.trim()).isPresent();
    }

    /** Client par matricule, email ou téléphone (plusieurs écritures du numéro sont essayées). */
    private Client trouverClient(String valeur) {
        String v = valeur.trim();
        if (v.toUpperCase(Locale.ROOT).startsWith("CLT-")) {
            Optional<Client> parMatricule = clientRepository.findFirstByMatriculeIgnoreCase(v);
            if (parMatricule.isPresent()) return parMatricule.get();
        }
        if (v.contains("@")) {
            return clientRepository.findFirstByEmailIgnoreCase(v)
                    .orElseThrow(() -> new BadRequestException("Aucun client avec l'email " + v + "."));
        }
        for (String tel : variantesTelephone(v)) {
            Optional<Client> c = clientRepository.findFirstByPhone(tel);
            if (c.isPresent()) return c.get();
        }
        throw new BadRequestException("Client introuvable : « " + v + " » (téléphone, email ou matricule d'un client existant).");
    }

    static List<String> variantesTelephone(String brut) {
        LinkedHashSet<String> variantes = new LinkedHashSet<>();
        String t = brut.trim();
        variantes.add(t);
        String compact = nettoyerTelephone(t);
        variantes.add(compact);
        String chiffres = compact.replaceAll("\\D", "");
        if (!chiffres.isEmpty()) {
            variantes.add("+" + chiffres);
            variantes.add(chiffres);
            if (chiffres.length() == 9) variantes.add("+221" + chiffres); // numéro sénégalais sans indicatif
        }
        return new ArrayList<>(variantes);
    }

    static String nettoyerTelephone(String brut) {
        String t = brut.trim().replaceAll("[\\s().-]", "");
        if (t.startsWith("00")) t = "+" + t.substring(2);
        return t;
    }

    private static void verifierTelephone(String tel, String libelle) {
        long chiffres = tel.chars().filter(Character::isDigit).count();
        if (!tel.matches("\\+?[0-9]+") || chiffres < 7 || chiffres > 15) {
            throw new BadRequestException(libelle + " invalide : " + tel + ".");
        }
    }

    private static String requis(Map<String, String> v, String cle, String libelle) {
        String val = v.get(cle);
        if (vide(val)) throw new BadRequestException("Colonne « " + libelle + " » obligatoire.");
        return val.trim();
    }

    private static boolean vide(String s) {
        return s == null || s.isBlank();
    }

    private static String texte(String s) {
        return vide(s) ? null : s.trim();
    }

    private static Double decimal(String s, String libelle) {
        if (vide(s)) return null;
        String n = s.trim().replace(' ', ' ').replace(' ', ' ').replace(" ", "").replace(',', '.');
        try {
            return Double.parseDouble(n);
        } catch (NumberFormatException e) {
            throw new BadRequestException("« " + libelle + " » doit être un nombre (valeur : " + s.trim() + ").");
        }
    }

    private static Integer entier(String s, String libelle) {
        Double d = decimal(s, libelle);
        if (d == null) return null;
        if (d != Math.floor(d)) throw new BadRequestException("« " + libelle + " » doit être un nombre entier.");
        return d.intValue();
    }

    static String normaliser(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }
}
