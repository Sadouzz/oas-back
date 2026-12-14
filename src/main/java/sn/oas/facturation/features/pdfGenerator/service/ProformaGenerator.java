package sn.oas.facturation.features.pdfGenerator.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import sn.oas.facturation.features.fiscal.service.FiscalConfigurationService;
import sn.oas.facturation.features.notification.service.ClientEmailTemplateDefaults;
import sn.oas.facturation.features.notification.service.ClientEmailTemplateService;
import sn.oas.facturation.features.proforma.data.entity.Proforma;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Service
public class ProformaGenerator {

    private final HtmlToPdfService htmlToPdfService;
    private final FiscalConfigurationService fiscalConfigurationService;
    private final ClientEmailTemplateService clientEmailTemplateService;

    public ProformaGenerator(HtmlToPdfService htmlToPdfService, FiscalConfigurationService fiscalConfigurationService) {
        this(htmlToPdfService, fiscalConfigurationService, null);
    }

    @Autowired
    public ProformaGenerator(HtmlToPdfService htmlToPdfService,
                             FiscalConfigurationService fiscalConfigurationService,
                             ClientEmailTemplateService clientEmailTemplateService) {
        this.htmlToPdfService = htmlToPdfService;
        this.fiscalConfigurationService = fiscalConfigurationService;
        this.clientEmailTemplateService = clientEmailTemplateService;
    }

    public byte[] genererProformaPdf(Proforma p) {
        return genererProformaPdf(p, "AVEC_ENTETE");
    }

    public byte[] genererProformaPdf(Proforma p, String layoutKey) {
        String html = construireHtmlProforma(p);
        var ownerAtWork = p.getClient();
        if (ownerAtWork == null) ownerAtWork = p.getOrdreReparation() == null ? null : p.getOrdreReparation().getClient();
        if (ownerAtWork == null && p.getOrdreReparation() != null && p.getOrdreReparation().getVehicule() != null)
            ownerAtWork = p.getOrdreReparation().getVehicule().getClient();
        String clientNom = ownerAtWork != null ? ownerAtWork.getFirstName() + " " + ownerAtWork.getLastName() : "";
        var pdfVehicle = p.getVehicule() != null ? p.getVehicule() : p.getOrdreReparation() == null ? null : p.getOrdreReparation().getVehicule();
        String marque = pdfVehicle == null ? "" : safe(pdfVehicle.getMarque());
        String modele = pdfVehicle == null ? "" : safe(pdfVehicle.getModele());
        String immat = pdfVehicle == null ? "" : safe(pdfVehicle.getImmatriculation());
        String tauxTimbre = tauxTimbreFiscal(p);
        var tokens = java.util.Map.ofEntries(
                java.util.Map.entry("numero", safe(p.getNumero())), java.util.Map.entry("clientNom", clientNom),
                java.util.Map.entry("marque", marque), java.util.Map.entry("modele", modele),
                java.util.Map.entry("immatriculation", immat),
                java.util.Map.entry("montantHT", p.getMontantHT() == null ? "0" : p.getMontantHT().toPlainString()),
                java.util.Map.entry("tvaApplicable", Boolean.TRUE.equals(p.getTvaApplicable()) ? "Oui" : "Non"),
                java.util.Map.entry("montantTVA", Boolean.FALSE.equals(p.getTvaApplicable()) ? "Non appliquée" : p.getMontantTVA() == null ? "0" : p.getMontantTVA().toPlainString()),
                java.util.Map.entry("tauxRemiseClient", p.getTauxRemiseClient() == null ? "0" : p.getTauxRemiseClient().toPlainString()),
                java.util.Map.entry("montantRemiseClient", p.getMontantRemiseClient() == null ? "0" : p.getMontantRemiseClient().toPlainString()),
                java.util.Map.entry("montantTTC", p.calculerMontantTtcAvecTimbre().toPlainString()),
                java.util.Map.entry("timbreFiscalRate", tauxTimbre),
                java.util.Map.entry("remarque", p.getRemarque() == null ? "" : p.getRemarque()));
        byte[] configuredTemplate = htmlToPdfService.genererTemplatePdfSiConfigure(
                "PROFORMA", layoutKey, tokens, noticeTimbreFiscal(p, tauxTimbre));
        return configuredTemplate != null ? configuredTemplate
                : htmlToPdfService.genererHtmlEnPdf(html, "PROFORMA", tokens, layoutKey);
    }

    private String tauxTimbreFiscal(Proforma proforma) {
        BigDecimal rate = proforma.getTimbreFiscalRate();
        if (rate == null) rate = fiscalConfigurationService.getCurrent().getTimbreFiscalRate();
        return rate.stripTrailingZeros().toPlainString();
    }

    private String noticeTimbreFiscal(Proforma proforma, String rate) {
        boolean timbreHistorique = proforma.getMontantTimbre() != null && proforma.getMontantTimbre().signum() > 0;
        boolean tvaApplicable = Boolean.TRUE.equals(proforma.getTvaApplicable())
                || (proforma.getTvaApplicable() == null && proforma.getMontantTVA() != null
                    && proforma.getMontantTVA().signum() > 0);
        String codeDetail = timbreHistorique
                ? ClientEmailTemplateDefaults.CODE_PROFORMA_NOTICE_TIMBRE_HISTORIQUE
                : ClientEmailTemplateDefaults.CODE_PROFORMA_NOTICE_SANS_TIMBRE;
        String codeRegime = tvaApplicable
                ? ClientEmailTemplateDefaults.CODE_PROFORMA_NOTICE_REGIME_TVA
                : ClientEmailTemplateDefaults.CODE_PROFORMA_NOTICE_REGIME_HT;
        var vars = java.util.Map.of("rate", rate == null ? "" : rate);
        String detailTotal = resolveNoticeText(codeDetail, vars);
        String regimeFacture = resolveNoticeText(codeRegime, vars);
        return "<div style=\"margin-top:10px;padding:8px;border:1px solid #d9e2ec;font-size:9pt;\">"
                + detailTotal + " " + regimeFacture
                + "</div>";
    }

    private String resolveNoticeText(String code, java.util.Map<String, String> vars) {
        if (clientEmailTemplateService != null) {
            return clientEmailTemplateService.renderSectionText(code, vars);
        }
        return ClientEmailTemplateDefaults.applyPlaceholders(
                ClientEmailTemplateDefaults.getDefault(code).getSectionBody(), vars);
    }

    private String construireHtmlProforma(Proforma p) {
        String numero   = safe(p.getNumero());
        String agentNom = p.getAgent() != null
                ? p.getAgent().getFirstName() + " " + p.getAgent().getLastName() : "";
        String dateDoc  = p.getDateCreation() != null
                ? p.getDateCreation().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")) : "";
        String numBc    = p.getBonDeCommande() != null ? safe(p.getBonDeCommande().getNumero()) : "";

        String clientNum = "", clientNom = "", clientTel = "", clientEmail = "", clientAdresse = "";
        String annee = "", marque = "", modele = "", immat = "", chassis = "";
        String km = p.getKilometrage() != null ? String.valueOf(p.getKilometrage().longValue()) : "";

        var v = p.getVehicule() != null ? p.getVehicule() : p.getOrdreReparation() == null ? null : p.getOrdreReparation().getVehicule();
        if (v != null) {
            annee  = v.getAnnee() != null ? String.valueOf(v.getAnnee()) : "";
            marque = safe(v.getMarque());
            modele = safe(v.getModele());
            immat  = safe(v.getImmatriculation());
            chassis = safe(v.getNumeroChassis());
            var client = p.getClient();
            if (client == null && p.getOrdreReparation() != null) client = p.getOrdreReparation().getClient();
            if (client == null) client = v.getClient();
            if (client != null) {
                clientNum    = String.valueOf(client.getId());
                clientNom    = client.getFirstName() + " " + client.getLastName();
                clientTel    = safe(client.getPhone());
                clientEmail  = safe(client.getEmail());
                clientAdresse = safe(client.getAdresse());
            }
        }

        DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.FRENCH);
        sym.setGroupingSeparator('.'); sym.setDecimalSeparator(',');
        DecimalFormat df = new DecimalFormat("#,##0", sym);

        String totalHT     = p.getMontantHT()     != null ? df.format(p.getMontantHT())     : "0";
        BigDecimal remiseGenerale = BigDecimal.ZERO;
        String remiseClient = p.getMontantRemiseClient() != null && p.getMontantRemiseClient().signum() > 0
                ? "Remise compte client sur les pi\u00e8ces (" + safe(p.getTauxRemiseClient() == null ? "0" : p.getTauxRemiseClient().toPlainString()) + " %) : " + df.format(p.getMontantRemiseClient()) + " F CFA"
                : "";
        String totalTVA    = Boolean.FALSE.equals(p.getTvaApplicable()) ? "Non appliquée" : p.getMontantTVA() != null ? df.format(p.getMontantTVA()) : "0";
        String totalTimbre = p.getMontantTimbre() != null ? df.format(p.getMontantTimbre()) : "0";
        BigDecimal montantTtcAvecTimbre = p.calculerMontantTtcAvecTimbre();
        String totalTTC    = df.format(montantTtcAvecTimbre);
        String totalTTCLettres = montantEnLettres(montantTtcAvecTimbre);
        String noticeTimbre = noticeTimbreFiscal(p, tauxTimbreFiscal(p));

        String remarques = "";
        if (p.getRemarque() != null) {
            remarques = p.getRemarque()
                .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\r\n", "<br/>").replace("\n", "<br/>");
        }

        // Lignes pièces
        StringBuilder lignesPieces = new StringBuilder();
        if (p.getLignesFacturationPieces() != null) {
            for (var l : sn.oas.facturation.shared.OrdreAffichageLignes.plusRecentesEnPremier(
                    p.getLignesFacturationPieces(), sn.oas.facturation.features.facturation.data.entity.LigneFacturationPiece::getId)) {
                String ref = l.getPiece() != null ? safe(l.getPiece().getReference()) : "";
                String des = l.getPiece() != null ? safe(l.getPiece().getDesignation()) : safe(l.getDesignationPds());
                int qte = l.getQuantite() != null ? l.getQuantite() : 0;
                int pu  = l.getPrix()     != null ? l.getPrix()     : 0;
                BigDecimal brut = BigDecimal.valueOf((long) qte * pu);
                BigDecimal net = montantNet(brut, l.getTauxRemise());
                remiseGenerale = remiseGenerale.add(brut.subtract(net));
                lignesPieces.append("<tr>")
                    .append("<td>").append(ref).append("</td>")
                    .append("<td>").append(des).append("</td>")
                    .append("<td>").append(qte).append("</td>")
                    .append("<td>").append(df.format(l.getTauxRemise() == null ? BigDecimal.ZERO : l.getTauxRemise())).append("</td>")
                    .append("<td>").append(df.format(pu)).append("</td>")
                    .append("<td>").append(df.format(net)).append("</td>")
                    .append("</tr>");
            }
        }

        // Lignes main d'œuvre
        StringBuilder lignesMo = new StringBuilder();
        if (p.getLignesFacturationMainDoeuvres() != null) {
            for (var l : p.getLignesFacturationMainDoeuvres()) {
                String ref = l.getMainDoeuvre() != null ? String.valueOf(l.getMainDoeuvre().getId()) : "";
                String des = l.getMainDoeuvre() != null ? safe(l.getMainDoeuvre().getDescription()) : "";
                int h = l.getNbreHeure()    != null ? l.getNbreHeure()    : 0;
                int t = l.getTarifHoraire() != null ? l.getTarifHoraire() : 0;
                BigDecimal brut = BigDecimal.valueOf((long) h * t);
                BigDecimal net = montantNet(brut, l.getTauxRemise());
                remiseGenerale = remiseGenerale.add(brut.subtract(net));
                lignesMo.append("<tr>")
                    .append("<td>").append(ref).append("</td>")
                    .append("<td>").append(des).append("</td>")
                    .append("<td>").append(h).append("</td>")
                    .append("<td>").append(df.format(l.getTauxRemise() == null ? BigDecimal.ZERO : l.getTauxRemise())).append("</td>")
                    .append("<td>").append(df.format(t)).append("</td>")
                    .append("<td>").append(df.format(net)).append("</td>")
                    .append("</tr>");
            }
        }

        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<!DOCTYPE html PUBLIC \"-//W3C//DTD XHTML 1.0 Strict//EN\" "
            + "\"http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd\">\n"
            + "<html xmlns=\"http://www.w3.org/1999/xhtml\" xml:lang=\"fr\">\n"
            + "<head>\n"
            + "  <meta http-equiv=\"Content-Type\" content=\"text/html; charset=UTF-8\"/>\n"
            + "  <title>Proforma " + numero + "</title>\n"
            + "  <style type=\"text/css\">\n"
            + "    body { font-family: Helvetica, Arial, sans-serif; font-size: 13px; margin: 20px; }\n"
            + "    table { background: white; width: 100%; border-collapse: collapse; }\n"
            + "    .ht th { vertical-align: top; padding: 4px 8px; font-weight: normal; }\n"
            + "    .ht th.l { width: 38%; text-align: left; }\n"
            + "    .ht th.m { width: 20%; text-align: left; }\n"
            + "    .ht th.r { width: 42%; text-align: left; }\n"
            + "    .title { font-size: 14px; font-weight: bold; text-decoration: underline; }\n"
            + "    .dt { font-size: 12px; border: 1px solid #000; }\n"
            + "    .dt th, .dt td { border: 1px solid #000; padding: 4px 6px; text-align: center; }\n"
            + "    .dt thead tr { background-color: #f5f5f0; }\n"
            + "    .sc { text-align: center; font-size: 12px; margin: 6px 0; }\n"
            + "    .tt { font-size: 14px; border: 1px solid #000; margin: 0 auto; width: auto; }\n"
            + "    .tt th { border: 1px solid #000; padding: 4px 10px; background-color: #f5f5f0; }\n"
            + "    .tt td { border: 1px solid #000; padding: 4px 10px; text-align: center; font-weight: bold; }\n"
            + "    u { text-decoration: underline; }\n"
            + "  </style>\n"
            + "</head>\n<body>\n"

            // En-tête
            + "<table class=\"ht\"><tr>\n"
            + "  <th class=\"l\"><span class=\"title\">PROFORMA :</span><br/>Num. DK/" + numero + "<br/><br/>\n"
            + "    <strong><u>BON DE COMMANDE :</u></strong><br/> " + numBc + "<br/><br/></th>\n"
            + "  <th class=\"m\">Agent : " + agentNom + "<br/><br/><br/><br/><br/></th>\n"
            + "  <th class=\"r\">Dakar le " + dateDoc + "<br/><br/>\n"
            + "    <u>CLIENT</u> Num. " + clientNum + "<br/>\n"
            + "    Nom : " + clientNom + "<br/>\n"
            + "    T&#233;l : " + clientTel + "<br/>\n"
            + "    Email : " + clientEmail + "<br/>\n"
            + "    Adresse : " + clientAdresse + "<br/></th>\n"
            + "</tr></table>\n<br/>\n"

            // Véhicule
            + "<table class=\"dt\"><thead><tr>\n"
            + "  <th style=\"width:14%\">Ann&#233;e</th><th style=\"width:16%\">Marque</th>\n"
            + "  <th style=\"width:16%\">Mod&#232;le</th><th style=\"width:17%\">No. immatriculation</th>\n"
            + "  <th style=\"width:11%\">Kilom&#233;trage</th><th style=\"width:26%\">No. chassie</th>\n"
            + "</tr></thead><tbody><tr>\n"
            + "  <td>" + annee + "</td><td>" + marque + "</td><td>" + modele + "</td>\n"
            + "  <td>" + immat + "</td><td>" + km + "</td><td>" + chassis + "</td>\n"
            + "</tr></tbody></table>\n<br/>\n"

            // Pièces
            + "<table class=\"dt\"><thead><tr>\n"
            + "  <th style=\"width:15%\">R&#233;f&#233;rence</th>\n"
            + "  <th style=\"width:43%\">D&#233;signation</th>\n"
            + "  <th style=\"width:7%\">Qt&#233;</th>\n"
            + "  <th style=\"width:7%\">Rem.(%)</th>\n"
            + "  <th style=\"width:13%\">Prix unitaire</th>\n"
            + "  <th style=\"width:13%\">Total</th>\n"
            + "</tr></thead><tbody>" + lignesPieces + "</tbody></table>\n<br/>\n"

            // Main d'œuvre
            + "<div class=\"sc\">Mains d&#39;oeuvre</div>\n"
            + "<table class=\"dt\"><thead><tr>\n"
            + "  <th style=\"width:13%\">R&#233;f&#233;rence</th>\n"
            + "  <th style=\"width:42%\">D&#233;signation</th>\n"
            + "  <th style=\"width:7%\">Heures</th>\n"
            + "  <th style=\"width:8%\">Rem.(%)</th>\n"
            + "  <th style=\"width:15%\">Prix unitaire</th>\n"
            + "  <th style=\"width:15%\">Total net</th>\n"
            + "</tr></thead><tbody>" + lignesMo + "</tbody></table>\n<br/>\n"

            // Remarques
            + "<table class=\"dt\"><thead><tr><th>Remarques</th></tr></thead>\n"
            + "<tbody><tr><td style=\"text-align:left;\">" + remarques + "</td></tr></tbody></table>\n"
            + "<br/><br/>\n"

            + (remiseClient.isEmpty() ? "" : "<p style=\"text-align:right;font-weight:bold;\">" + remiseClient + "</p>\n")
            + (remiseGenerale.signum() == 0 ? "" : "<p style=\"text-align:right;font-weight:bold;\">Remises générales par ligne : " + df.format(remiseGenerale) + " F CFA</p>\n")

            // Totaux
            + "<table class=\"tt\"><thead><tr>\n"
            + "  <th style=\"width:22%\">Total HT</th>\n"
            + "  <th style=\"width:20%\">TVA</th>\n"
            + "  <th style=\"width:20%\">Timbre</th>\n"
            + "  <th style=\"width:22%\">Montant Total TTC</th>\n"
            + "</tr></thead><tbody>\n"
            + "  <tr><td>" + totalHT + "</td><td>" + totalTVA + "</td><td>" + totalTimbre + "</td><td>" + totalTTC + "</td></tr>\n"
            + "  <tr><td colspan=\"4\" style=\"text-align:center;font-style:italic;font-weight:normal;\">"
            + totalTTCLettres + "</td></tr>\n"
            + "</tbody></table>\n"
            + noticeTimbre + "\n"
            + "</body>\n</html>\n";
    }

    private String safe(String val) { return val != null ? val : ""; }

    private BigDecimal montantNet(BigDecimal brut, BigDecimal tauxRemise) {
        BigDecimal taux = tauxRemise == null ? BigDecimal.ZERO : tauxRemise;
        return brut.multiply(BigDecimal.valueOf(100).subtract(taux))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    private String montantEnLettres(BigDecimal montant) {
        if (montant == null) return "zéro franc CFA";
        long val = montant.setScale(0, RoundingMode.HALF_UP).longValue();
        if (val == 0) return "zéro franc CFA";
        return convertirEntierEnLettres(val) + (val > 1 ? " francs CFA" : " franc CFA");
    }

    private String convertirEntierEnLettres(long n) {
        if (n < 0) return "moins " + convertirEntierEnLettres(-n);
        if (n == 0) return "";
        String[] u = {"","un","deux","trois","quatre","cinq","six","sept","huit","neuf",
                      "dix","onze","douze","treize","quatorze","quinze","seize",
                      "dix-sept","dix-huit","dix-neuf"};
        String[] d = {"","","vingt","trente","quarante","cinquante","soixante",
                      "soixante","quatre-vingt","quatre-vingt"};
        if (n < 20) return u[(int)n];
        if (n < 100) {
            int diz = (int)(n/10), unite = (int)(n%10);
            if (diz == 7 || diz == 9) return d[diz] + "-" + u[(int)(n - diz*10 + 10)];
            return d[diz] + (unite > 0 ? (unite == 1 && diz != 8 ? " et " : "-") + u[unite] : (diz == 8 ? "s" : ""));
        }
        if (n < 1000) {
            long c = n/100, r = n%100;
            return (c == 1 ? "cent" : u[(int)c] + " cent" + (r == 0 && c > 1 ? "s" : ""))
                   + (r > 0 ? " " + convertirEntierEnLettres(r) : "");
        }
        if (n < 1_000_000L) {
            long m = n/1000, r = n%1000;
            return (m == 1 ? "mille" : convertirEntierEnLettres(m) + " mille")
                   + (r > 0 ? " " + convertirEntierEnLettres(r) : "");
        }
        if (n < 1_000_000_000L) {
            long m = n/1_000_000, r = n%1_000_000;
            return convertirEntierEnLettres(m) + (m > 1 ? " millions" : " million")
                   + (r > 0 ? " " + convertirEntierEnLettres(r) : "");
        }
        long m = n/1_000_000_000L, r = n%1_000_000_000L;
        return convertirEntierEnLettres(m) + (m > 1 ? " milliards" : " milliard")
               + (r > 0 ? " " + convertirEntierEnLettres(r) : "");
    }
}
