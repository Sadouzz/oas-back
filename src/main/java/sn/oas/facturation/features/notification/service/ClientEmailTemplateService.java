package sn.oas.facturation.features.notification.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import sn.oas.facturation.features.notification.data.entity.ClientEmailTemplateConfig;
import sn.oas.facturation.features.notification.repository.ClientEmailTemplateConfigRepository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shared, email-client-safe presentation and French copy for messages sent to clients.
 * Templates are configurable in database via {@link ClientEmailTemplateConfigRepository},
 * with automatic fallback to {@link ClientEmailTemplateDefaults}.
 * Dynamic values are always escaped before they are inserted into the HTML document.
 */
@Service
public class ClientEmailTemplateService {

    private final ClientEmailTemplateConfigRepository templateConfigRepository;

    public ClientEmailTemplateService() {
        this.templateConfigRepository = null;
    }

    @Autowired
    public ClientEmailTemplateService(ClientEmailTemplateConfigRepository templateConfigRepository) {
        this.templateConfigRepository = templateConfigRepository;
    }

    public String ordreCree(String prenom, String numero, String immatriculation) {
        return renderConfigured(
                ClientEmailTemplateDefaults.CODE_ORDRE_CREE,
                prenom,
                List.of(new Detail("Référence du dossier", numero), new Detail("Véhicule", immatriculation)),
                Map.of("prenom", nz(prenom), "numero", nz(numero), "immatriculation", nz(immatriculation)),
                ""
        );
    }

    public String vehiculePret(String prenom, String numero, String immatriculation) {
        return renderConfigured(
                ClientEmailTemplateDefaults.CODE_VEHICULE_PRET,
                prenom,
                List.of(new Detail("Référence du dossier", numero), new Detail("Véhicule", immatriculation)),
                Map.of("prenom", nz(prenom), "numero", nz(numero), "immatriculation", nz(immatriculation)),
                ""
        );
    }

    public String vehiculeRestitue(String prenom, String numero, String immatriculation, int garantieMois, String document) {
        ClientEmailTemplateConfig tpl = resolveTemplate(ClientEmailTemplateDefaults.CODE_VEHICULE_RESTITUE);
        Map<String, String> vars = Map.of(
                "prenom", nz(prenom),
                "numero", nz(numero),
                "immatriculation", nz(immatriculation),
                "garantieMois", String.valueOf(garantieMois),
                "document", nz(document)
        );
        String footer = document == null && tpl.getFooterNote() != null && tpl.getFooterNote().contains("{document}")
                ? "Conservez ce message avec vos documents d’entretien."
                : ClientEmailTemplateDefaults.applyPlaceholders(tpl.getFooterNote(), vars);

        return render(
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getEyebrow(), vars),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getTitle(), vars),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getIntro(), vars),
                prenom,
                List.of(new Detail("Référence du dossier", numero), new Detail("Véhicule", immatriculation),
                        new Detail("Garantie", garantieMois + " mois à compter de la restitution")),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getSectionTitle(), vars),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getSectionBody(), vars),
                footer,
                ""
        );
    }

    public String facture(String prenom, String numero) {
        return renderConfigured(
                ClientEmailTemplateDefaults.CODE_FACTURE,
                prenom,
                List.of(new Detail("Référence de la facture", numero)),
                Map.of("prenom", nz(prenom), "numero", nz(numero)),
                ""
        );
    }

    public String proforma(String prenom, String numero, String informationComplementaire) {
        ClientEmailTemplateConfig tpl = resolveTemplate(ClientEmailTemplateDefaults.CODE_PROFORMA);
        Map<String, String> vars = Map.of("prenom", nz(prenom), "numero", nz(numero));
        String footer = ClientEmailTemplateDefaults.applyPlaceholders(tpl.getFooterNote(), vars);
        if (hasText(informationComplementaire)) {
            footer = (footer.isBlank() ? "" : footer + " ") + informationComplementaire;
        }
        return render(
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getEyebrow(), vars),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getTitle(), vars),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getIntro(), vars),
                prenom,
                List.of(new Detail("Référence du proforma", numero)),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getSectionTitle(), vars),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getSectionBody(), vars),
                footer,
                ""
        );
    }

    public String proformaAvecDecision(String prenom, String numero, String acceptUrl, String rejectUrl,
            String informationComplementaire) {
        String actions = """
                <table role="presentation" cellpadding="0" cellspacing="0" style="margin:24px 0 8px;border-collapse:collapse">
                  <tr>
                    <td bgcolor="#16803c" style="border-radius:6px;text-align:center">
                      <a href="{{ACCEPT_URL}}" style="display:inline-block;padding:13px 20px;color:#ffffff;text-decoration:none;font-size:14px;font-weight:700">Accepter le proforma</a>
                    </td>
                    <td width="12" style="font-size:0">&nbsp;</td>
                    <td bgcolor="#b42318" style="border-radius:6px;text-align:center">
                      <a href="{{REJECT_URL}}" style="display:inline-block;padding:13px 20px;color:#ffffff;text-decoration:none;font-size:14px;font-weight:700">Refuser le proforma</a>
                    </td>
                  </tr>
                </table>
                """.replace("{{ACCEPT_URL}}", escape(acceptUrl)).replace("{{REJECT_URL}}", escape(rejectUrl));

        ClientEmailTemplateConfig tpl = resolveTemplate(ClientEmailTemplateDefaults.CODE_PROFORMA_AVEC_DECISION);
        Map<String, String> vars = Map.of("prenom", nz(prenom), "numero", nz(numero));
        String footer = ClientEmailTemplateDefaults.applyPlaceholders(tpl.getFooterNote(), vars);
        if (hasText(informationComplementaire)) {
            footer = (footer.isBlank() ? "" : footer + " ") + informationComplementaire;
        }
        return render(
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getEyebrow(), vars),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getTitle(), vars),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getIntro(), vars),
                prenom,
                List.of(new Detail("Référence du proforma", numero)),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getSectionTitle(), vars),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getSectionBody(), vars),
                footer,
                actions
        );
    }

    public String proformaDecisionConfirmee(String prenom, String numero, boolean accepted) {
        String decision = accepted ? "accepté" : "refusé";
        String sectionTitre = accepted ? "Prochaine étape" : "Suite de votre demande";
        String sectionTexte = accepted
                ? "Votre atelier a été informé de votre accord et peut poursuivre le traitement de votre dossier."
                : "Votre atelier a été informé de votre refus et pourra revenir vers vous si nécessaire.";
        Map<String, String> vars = new HashMap<>();
        vars.put("prenom", nz(prenom));
        vars.put("numero", nz(numero));
        vars.put("decision", decision);
        vars.put("sectionTitre", sectionTitre);
        vars.put("sectionTexte", sectionTexte);

        return renderConfigured(
                ClientEmailTemplateDefaults.CODE_PROFORMA_DECISION_CONFIRMEE,
                prenom,
                List.of(new Detail("Référence du proforma", numero), new Detail("Votre décision", accepted ? "Accepté" : "Refusé")),
                vars,
                ""
        );
    }

    public String factureDepuisProforma(String prenom, String numeroProforma, String numeroFacture) {
        return renderConfigured(
                ClientEmailTemplateDefaults.CODE_FACTURE_DEPUIS_PROFORMA,
                prenom,
                List.of(new Detail("Proforma", numeroProforma), new Detail("Facture", numeroFacture)),
                Map.of("prenom", nz(prenom), "numeroProforma", nz(numeroProforma), "numeroFacture", nz(numeroFacture)),
                ""
        );
    }

    public String devis(String prenom, String numero, String immatriculation) {
        return renderConfigured(
                ClientEmailTemplateDefaults.CODE_DEVIS,
                prenom,
                List.of(new Detail("Référence du devis", numero), new Detail("Véhicule", immatriculation)),
                Map.of("prenom", nz(prenom), "numero", nz(numero), "immatriculation", nz(immatriculation)),
                ""
        );
    }

    public String diagnostic(String prenom, String immatriculation) {
        return renderConfigured(
                ClientEmailTemplateDefaults.CODE_DIAGNOSTIC,
                prenom,
                List.of(new Detail("Véhicule", immatriculation)),
                Map.of("prenom", nz(prenom), "immatriculation", nz(immatriculation)),
                ""
        );
    }

    public String ficheAtelier(String prenom, String numero, String immatriculation) {
        return renderConfigured(
                ClientEmailTemplateDefaults.CODE_FICHE_ATELIER,
                prenom,
                List.of(new Detail("Référence de la fiche", numero), new Detail("Véhicule", immatriculation)),
                Map.of("prenom", nz(prenom), "numero", nz(numero), "immatriculation", nz(immatriculation)),
                ""
        );
    }

    public String notification(String titre, String message) {
        return renderConfigured(
                ClientEmailTemplateDefaults.CODE_NOTIFICATION,
                null,
                List.of(),
                Map.of("titre", nz(titre), "message", nz(message)),
                ""
        );
    }

    public String bienvenue(String prenom) {
        return renderConfigured(
                ClientEmailTemplateDefaults.CODE_BIENVENUE,
                prenom,
                List.of(),
                Map.of("prenom", nz(prenom)),
                ""
        );
    }

    public String nouvelleConnexion(String prenom, String adresseIp) {
        return renderConfigured(
                ClientEmailTemplateDefaults.CODE_NOUVELLE_CONNEXION,
                prenom,
                List.of(new Detail("Adresse IP", adresseIp)),
                Map.of("prenom", nz(prenom), "adresseIp", nz(adresseIp)),
                ""
        );
    }

    public String renderSectionText(String code, Map<String, String> vars) {
        ClientEmailTemplateConfig tpl = resolveTemplate(code);
        return ClientEmailTemplateDefaults.applyPlaceholders(tpl.getSectionBody(), vars);
    }

    private String renderConfigured(
            String code,
            String prenom,
            List<Detail> details,
            Map<String, String> vars,
            String actionsBlock) {
        ClientEmailTemplateConfig tpl = resolveTemplate(code);
        return render(
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getEyebrow(), vars),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getTitle(), vars),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getIntro(), vars),
                prenom,
                details,
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getSectionTitle(), vars),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getSectionBody(), vars),
                ClientEmailTemplateDefaults.applyPlaceholders(tpl.getFooterNote(), vars),
                actionsBlock
        );
    }

    private ClientEmailTemplateConfig resolveTemplate(String code) {
        ClientEmailTemplateConfig fallback = ClientEmailTemplateDefaults.getDefault(code);
        if (templateConfigRepository == null) {
            return fallback;
        }
        return templateConfigRepository.findById(code).orElse(fallback);
    }

    private String render(String eyebrow, String title, String intro, String prenom,
                          List<Detail> details, String sectionTitle, String sectionBody, String footerNote,
                          String actionsBlock) {
        StringBuilder rows = new StringBuilder();
        for (Detail detail : details) {
            rows.append("<tr><td style=\"padding:13px 16px;border-bottom:1px solid #e7ecf3;color:#6c7c93;font-size:12px;letter-spacing:.04em;text-transform:uppercase;width:42%;\">")
                    .append(escape(detail.label()))
                    .append("</td><td style=\"padding:13px 16px;border-bottom:1px solid #e7ecf3;color:#13355c;font-size:15px;font-weight:700;\">")
                    .append(escape(detail.value()))
                    .append("</td></tr>");
        }
        String detailsBlock = rows.isEmpty() ? "" : """
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="border:1px solid #e7ecf3;border-radius:10px;border-collapse:separate;border-spacing:0;overflow:hidden;margin:24px 0;background:#fbfcfd">
                  {{DETAIL_ROWS}}
                </table>
                """.replace("{{DETAIL_ROWS}}", rows.toString());
        String greeting = hasText(prenom)
                ? "Bonjour " + escape(prenom.trim()) + ","
                : "Bonjour,";

        String html = """
                <!doctype html>
                <html lang="fr">
                <head>
                  <meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                  <meta name="color-scheme" content="light"><meta name="supported-color-schemes" content="light">
                  <title>{{TITLE}}</title>
                  <style>@media screen and (max-width:620px){.email-shell{padding:16px 8px!important}.email-card{border-radius:12px!important}.email-content{padding:26px 22px!important}.email-heading{font-size:25px!important;line-height:1.2!important}.email-brand{padding:20px 22px!important}.email-footer{padding:18px 22px!important}}</style>
                </head>
                <body style="margin:0;padding:0;background:#f4f6fa;font-family:Arial,Helvetica,sans-serif;color:#14233b;-webkit-text-size-adjust:100%">
                  <div style="display:none;max-height:0;overflow:hidden;opacity:0;color:transparent">{{PREHEADER}}</div>
                  <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#f4f6fa;border-collapse:collapse">
                    <tr><td class="email-shell" align="center" style="padding:38px 16px">
                      <table role="presentation" class="email-card" width="100%" cellpadding="0" cellspacing="0" style="max-width:640px;background:#ffffff;border:1px solid #e7ecf3;border-radius:16px;overflow:hidden;border-collapse:separate;border-spacing:0">
                        <tr><td style="height:5px;background:#ef1a1a;font-size:0;line-height:0">&nbsp;</td></tr>
                        <tr><td class="email-brand" style="padding:24px 34px;background:#0c2742;color:#ffffff">
                          <table role="presentation" width="100%" cellpadding="0" cellspacing="0"><tr>
                            <td width="64" valign="middle" align="left">
                              <table role="presentation" width="56" height="56" cellpadding="0" cellspacing="0" bgcolor="#ffffff" style="width:56px;height:56px;border:1px solid #ef1a1a;border-collapse:separate;border-radius:28px">
                                <tr><td align="center" valign="middle" bgcolor="#ffffff" style="background:#ffffff;border-radius:28px">
                                  <img src="cid:oasLogo" width="48" height="48" alt="Logo Orient Auto Service" style="display:block;width:48px;height:48px;border:0;outline:none;text-decoration:none">
                                </td></tr>
                              </table>
                            </td>
                            <td valign="middle" style="padding-left:12px"><div style="color:#ffffff;font-size:14px;font-weight:700;letter-spacing:.12em">ORIENT AUTO SERVICE</div><div style="margin-top:4px;color:#b8c7d5;font-size:11px;letter-spacing:.04em">L’ENTRETIEN DE VOTRE VÉHICULE, EN TOUTE CONFIANCE</div></td>
                          </tr></table>
                        </td></tr>
                        <tr><td class="email-content" style="padding:38px 42px 34px">
                          <div style="margin-bottom:12px;color:#d61212;font-size:11px;font-weight:700;letter-spacing:.14em;text-transform:uppercase">{{EYEBROW}}</div>
                          <h1 class="email-heading" style="margin:0 0 22px;color:#0c2742;font-size:30px;line-height:1.18;font-weight:750;letter-spacing:-.02em">{{TITLE}}</h1>
                          <p style="margin:0 0 18px;color:#14233b;font-size:15px;line-height:1.75">{{INTRO}}</p>
                          <p style="margin:0;color:#14233b;font-size:15px;line-height:1.65">{{GREETING}}</p>
                          {{DETAILS}}
                          {{ACTIONS}}
                          <div style="margin:26px 0 0;padding:20px 22px;border-left:3px solid #ef1a1a;border-radius:0 10px 10px 0;background:#fde2e2">
                            <div style="margin:0 0 8px;color:#13355c;font-size:14px;font-weight:700">{{SECTION_TITLE}}</div>
                            <div style="color:#3c4d66;font-size:14px;line-height:1.7">{{SECTION_BODY}}</div>
                          </div>
                          <p style="margin:26px 0 0;color:#14233b;font-size:14px;line-height:1.7">Cordialement,<br><strong style="color:#0c2742">L’équipe Orient Auto Service</strong></p>
                        </td></tr>
                        <tr><td class="email-footer" style="padding:20px 42px;background:#f8fafb;border-top:1px solid #e7ecf3">
                          <p style="margin:0;color:#6c7c93;font-size:12px;line-height:1.6">{{FOOTER_NOTE}}</p>
                          <p style="margin:10px 0 0;color:#9aa8bd;font-size:11px;line-height:1.5">Ce message est lié au suivi de votre dossier chez Orient Auto Service. Merci de ne pas partager les documents joints sans précaution.</p>
                        </td></tr>
                      </table>
                    </td></tr>
                  </table>
                </body>
                </html>
                """;
        return html.replace("{{TITLE}}", escape(title))
                .replace("{{PREHEADER}}", escape(intro))
                .replace("{{EYEBROW}}", escape(eyebrow))
                .replace("{{INTRO}}", escape(intro))
                .replace("{{GREETING}}", greeting)
                .replace("{{DETAILS}}", detailsBlock)
                .replace("{{ACTIONS}}", actionsBlock)
                .replace("{{SECTION_TITLE}}", escape(sectionTitle))
                .replace("{{SECTION_BODY}}", escape(sectionBody))
                .replace("{{FOOTER_NOTE}}", escape(footerNote));
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }

    private static String escape(String value) {
        if (value == null) return "—";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;").replace("\n", "<br>");
    }

    private record Detail(String label, String value) { }
}
