package sn.oas.facturation.features.notification.service;

import sn.oas.facturation.features.notification.data.entity.ClientEmailTemplateConfig;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Défauts des messages email clients et résolution des placeholders ({...}).
 */
public final class ClientEmailTemplateDefaults {

    public static final String CODE_ORDRE_CREE = "ORDRE_CREE";
    public static final String CODE_VEHICULE_PRET = "VEHICULE_PRET";
    public static final String CODE_VEHICULE_RESTITUE = "VEHICULE_RESTITUE";
    public static final String CODE_FACTURE = "FACTURE";
    public static final String CODE_PROFORMA = "PROFORMA";
    public static final String CODE_PROFORMA_AVEC_DECISION = "PROFORMA_AVEC_DECISION";
    public static final String CODE_PROFORMA_DECISION_CONFIRMEE = "PROFORMA_DECISION_CONFIRMEE";
    public static final String CODE_FACTURE_DEPUIS_PROFORMA = "FACTURE_DEPUIS_PROFORMA";
    public static final String CODE_DEVIS = "DEVIS";
    public static final String CODE_DIAGNOSTIC = "DIAGNOSTIC";
    public static final String CODE_FICHE_ATELIER = "FICHE_ATELIER";
    public static final String CODE_NOTIFICATION = "NOTIFICATION";
    public static final String CODE_BIENVENUE = "BIENVENUE";
    public static final String CODE_NOUVELLE_CONNEXION = "NOUVELLE_CONNEXION";
    public static final String CODE_PROFORMA_NOTICE_TIMBRE_HISTORIQUE = "PROFORMA_NOTICE_TIMBRE_HISTORIQUE";
    public static final String CODE_PROFORMA_NOTICE_SANS_TIMBRE = "PROFORMA_NOTICE_SANS_TIMBRE";
    public static final String CODE_PROFORMA_NOTICE_REGIME_TVA = "PROFORMA_NOTICE_REGIME_TVA";
    public static final String CODE_PROFORMA_NOTICE_REGIME_HT = "PROFORMA_NOTICE_REGIME_HT";

    private static final Map<String, ClientEmailTemplateConfig> DEFAULTS = new LinkedHashMap<>();

    static {
        register(CODE_ORDRE_CREE,
                "Ouverture d'un ordre de réparation",
                "SUIVI DE VOTRE VÉHICULE",
                "Votre prise en charge est ouverte",
                "Le dossier de prise en charge de votre véhicule est maintenant ouvert chez Orient Auto Service. Il permet à notre équipe de suivre chaque étape de l’intervention et de centraliser les informations utiles.",
                "Les prochaines étapes",
                "Notre équipe examine les éléments relevés à la réception. Les travaux envisagés et leur coût vous seront présentés pour validation avant leur réalisation.",
                "Conservez la référence de votre dossier pour faciliter vos échanges avec l’atelier.",
                "{prenom}, {numero}, {immatriculation}");

        register(CODE_VEHICULE_PRET,
                "Véhicule prêt à être récupéré",
                "SUIVI DE VOTRE VÉHICULE",
                "Votre véhicule est prêt",
                "Les interventions prévues sont terminées. Votre véhicule peut désormais être récupéré auprès de votre atelier.",
                "Avant votre déplacement",
                "Nous vous invitons à contacter votre atelier pour confirmer ses horaires et organiser le retrait de votre véhicule.",
                "Notre équipe reste disponible pour répondre à vos questions sur la restitution.",
                "{prenom}, {numero}, {immatriculation}");

        register(CODE_VEHICULE_RESTITUE,
                "Restitution du véhicule et conditions de garantie",
                "LIVRAISON DE VOTRE VÉHICULE",
                "Votre véhicule vous a été restitué",
                "La restitution de votre véhicule a été enregistrée avec votre signature. Merci de votre confiance.",
                "Conditions de garantie",
                "Pour cette réparation, votre véhicule bénéficie de {garantieMois} mois de garantie à compter de ce jour. Passé ce délai, OAS décline toute responsabilité concernant les travaux réalisés.",
                "Votre {document} est jointe au format PDF. Conservez-la avec vos documents d’entretien.",
                "{prenom}, {numero}, {immatriculation}, {garantieMois}, {document}");

        register(CODE_FACTURE,
                "Envoi de facture",
                "DOCUMENT DE FACTURATION",
                "Votre facture est disponible",
                "La facture correspondant à votre dossier est jointe à ce message. Elle récapitule les prestations et les montants associés.",
                "Pour le règlement",
                "Retrouvez les modalités de paiement et le suivi de votre dossier dans votre espace client. Si vous avez une question sur une ligne de la facture, votre atelier pourra vous apporter les précisions nécessaires.",
                "La facture est jointe au format PDF. Nous vous conseillons de la conserver avec vos documents d’entretien.",
                "{prenom}, {numero}");

        register(CODE_PROFORMA,
                "Envoi de proforma",
                "DOCUMENT À CONSULTER",
                "Votre proposition de travaux est prête",
                "Nous vous transmettons le proforma associé à votre véhicule. Ce document détaille les travaux envisagés et leur estimation afin que vous puissiez les examiner avant de prendre votre décision.",
                "Votre validation",
                "Consultez le document joint puis donnez votre accord depuis votre espace client. Les travaux prévus sur ce document restent soumis à votre validation.",
                "Le proforma est joint au format PDF et reste consultable dans votre espace client.",
                "{prenom}, {numero}");

        register(CODE_PROFORMA_AVEC_DECISION,
                "Envoi de proforma avec boutons Accepter / Refuser",
                "DOCUMENT À CONSULTER",
                "Votre proposition de travaux est prête",
                "Nous vous transmettons le proforma associé à votre véhicule. Le document PDF joint détaille les travaux prévus et leur montant. Il s'agit d'une proposition en attente de votre décision.",
                "Votre décision",
                "Après avoir consulté le document, indiquez si vous acceptez ou refusez cette proposition. Votre choix sera transmis à votre atelier.",
                "Le proforma est joint à ce message. Les liens de décision sont valables pendant 7 jours.",
                "{prenom}, {numero}");

        register(CODE_PROFORMA_DECISION_CONFIRMEE,
                "Confirmation de décision sur proforma",
                "CONFIRMATION DE VOTRE DÉCISION",
                "Votre choix a bien été enregistré",
                "Nous vous confirmons que le proforma {numero} a été {decision} conformément à votre choix.",
                "{sectionTitre}",
                "{sectionTexte}",
                "Merci d'avoir répondu à la proposition d'Orient Auto Service.",
                "{prenom}, {numero}, {decision}");

        register(CODE_FACTURE_DEPUIS_PROFORMA,
                "Conversion d'un proforma en facture",
                "DOCUMENT DE FACTURATION",
                "Votre facture remplace le proforma",
                "Le proforma a été converti en facture. Le document définitif est joint à ce message pour vos démarches et votre suivi.",
                "À retenir",
                "Utilisez désormais la référence de facture pour toute question relative au règlement ou au suivi de ce dossier.",
                "La facture est jointe au format PDF et disponible dans votre espace client.",
                "{prenom}, {numeroProforma}, {numeroFacture}");

        register(CODE_DEVIS,
                "Envoi de devis prévisionnel",
                "DOCUMENT À CONSULTER",
                "Votre devis prévisionnel est prêt",
                "Vous trouverez en pièce jointe le devis prévisionnel préparé pour votre véhicule. Il vous permet de prendre connaissance de l’estimation avant la suite de la prise en charge.",
                "Besoin d’une précision ?",
                "Votre atelier peut vous expliquer le contenu du devis et répondre à vos questions avant toute décision.",
                "Le devis est joint au format PDF. Pensez à le conserver pour vos échanges avec l’atelier.",
                "{prenom}, {numero}, {immatriculation}");

        register(CODE_DIAGNOSTIC,
                "Envoi du diagnostic véhicule",
                "DOCUMENT DE SUIVI",
                "Le diagnostic de votre véhicule est disponible",
                "Le diagnostic réalisé dans le cadre de votre prise en charge est joint à ce message. Il rassemble les constats consignés par l’équipe technique.",
                "Pour la suite",
                "Prenez le temps de consulter le document. Votre atelier pourra vous présenter les constats et vous expliquer les interventions éventuellement recommandées.",
                "Le diagnostic est joint au format PDF et peut être conservé avec le carnet d’entretien de votre véhicule.",
                "{prenom}, {immatriculation}");

        register(CODE_FICHE_ATELIER,
                "Confirmation de réception atelier",
                "DOCUMENTS DE RÉCEPTION",
                "Votre réception atelier est confirmée",
                "La réception de votre véhicule a été enregistrée. Vous trouverez en pièces jointes la fiche atelier ainsi que les conditions générales de réparation acceptées lors de la réception.",
                "À conserver",
                "Ces documents récapitulent les informations de réception et les conditions associées à la prise en charge. Gardez-les à portée de main pendant le suivi de votre véhicule.",
                "Deux documents PDF sont joints : la fiche atelier et les conditions générales de réparation.",
                "{prenom}, {numero}, {immatriculation}");

        register(CODE_NOTIFICATION,
                "Notification générique client",
                "INFORMATION CLIENT",
                "{titre}",
                "{message}",
                "Votre espace client",
                "Retrouvez le suivi de votre véhicule et les informations liées à votre dossier dans votre espace client.",
                "Vous recevez ce message au titre du suivi de votre relation avec Orient Auto Service.",
                "{titre}, {message}");

        register(CODE_BIENVENUE,
                "Bienvenue lors de la création du compte client",
                "BIENVENUE CHEZ OAS",
                "Votre espace client est prêt",
                "Votre compte Orient Auto Service a bien été créé. Vous pouvez désormais utiliser votre espace client pour retrouver vos véhicules, vos rendez-vous et les informations de suivi mises à votre disposition.",
                "Un point de suivi centralisé",
                "Vos documents et les principales étapes de prise en charge sont regroupés au même endroit pour vous permettre de suivre plus facilement l’entretien de votre véhicule.",
                "Nous vous remercions de votre confiance et vous souhaitons la bienvenue chez Orient Auto Service.",
                "{prenom}");

        register(CODE_NOUVELLE_CONNEXION,
                "Alerte de nouvelle connexion client",
                "SÉCURITÉ DE VOTRE COMPTE",
                "Une nouvelle connexion a été détectée",
                "Une connexion à votre compte Orient Auto Service vient d’être enregistrée. Si vous en êtes à l’origine, aucune action n’est nécessaire.",
                "Vous ne reconnaissez pas cette connexion ?",
                "Par précaution, modifiez votre mot de passe et contactez le support de votre atelier afin de sécuriser votre compte.",
                "Ce message est envoyé automatiquement pour vous aider à garder le contrôle de votre compte.",
                "{prenom}, {adresseIp}");

        register(CODE_PROFORMA_NOTICE_TIMBRE_HISTORIQUE,
                "Notice proforma : timbre historique conservé",
                "MENTION PROFORMA",
                "Timbre historique conservé",
                "",
                "Information timbre fiscal",
                "Le montant de timbre historique déjà enregistré sur ce proforma est conservé dans son total.",
                "",
                "");

        register(CODE_PROFORMA_NOTICE_SANS_TIMBRE,
                "Notice proforma : aucun timbre ajouté",
                "MENTION PROFORMA",
                "Aucun timbre sur proforma",
                "",
                "Information timbre fiscal",
                "Aucun timbre n'est ajouté au total de ce proforma.",
                "",
                "");

        register(CODE_PROFORMA_NOTICE_REGIME_TVA,
                "Notice proforma : facture émise avec TVA",
                "MENTION PROFORMA",
                "Régime fiscal avec TVA",
                "",
                "Information régime TVA",
                "La facture émise avec TVA ne portera pas de timbre fiscal.",
                "",
                "");

        register(CODE_PROFORMA_NOTICE_REGIME_HT,
                "Notice proforma : facture émise en HT (timbre 1%)",
                "MENTION PROFORMA",
                "Régime fiscal HT et timbre fiscal",
                "",
                "Information timbre fiscal HT",
                "Si une facture est émise en HT à partir de ce proforma, le timbre fiscal au taux de {rate} % sera inclus une seule fois dans le total de la facture, dès son émission.",
                "",
                "{rate}");
    }

    private ClientEmailTemplateDefaults() {
    }

    private static void register(
            String code,
            String libelle,
            String eyebrow,
            String title,
            String intro,
            String sectionTitle,
            String sectionBody,
            String footerNote,
            String placeholders) {
        DEFAULTS.put(code, ClientEmailTemplateConfig.builder()
                .code(code)
                .libelle(libelle)
                .eyebrow(eyebrow)
                .title(title)
                .intro(intro)
                .sectionTitle(sectionTitle)
                .sectionBody(sectionBody)
                .footerNote(footerNote)
                .placeholdersDisponibles(placeholders)
                .build());
    }

    public static Map<String, ClientEmailTemplateConfig> all() {
        return DEFAULTS;
    }

    public static ClientEmailTemplateConfig getDefault(String code) {
        ClientEmailTemplateConfig d = DEFAULTS.get(code);
        if (d == null) return null;
        return ClientEmailTemplateConfig.builder()
                .code(d.getCode())
                .libelle(d.getLibelle())
                .eyebrow(d.getEyebrow())
                .title(d.getTitle())
                .intro(d.getIntro())
                .sectionTitle(d.getSectionTitle())
                .sectionBody(d.getSectionBody())
                .footerNote(d.getFooterNote())
                .placeholdersDisponibles(d.getPlaceholdersDisponibles())
                .build();
    }

    public static String applyPlaceholders(String template, Map<String, String> vars) {
        if (template == null) return "";
        String result = template;
        if (vars != null) {
            for (Map.Entry<String, String> e : vars.entrySet()) {
                String value = e.getValue() != null ? e.getValue() : "";
                result = result.replace("{" + e.getKey() + "}", value);
            }
        }
        return result;
    }
}
