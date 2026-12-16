package sn.oas.facturation.features.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ClientEmailTemplateUpdateRequest(
        @NotBlank(message = "Le surtitre (eyebrow) est obligatoire")
        String eyebrow,
        @NotBlank(message = "Le titre est obligatoire")
        String title,
        @NotNull(message = "Le texte d'introduction ne doit pas être null")
        String intro,
        @NotBlank(message = "Le titre de section est obligatoire")
        String sectionTitle,
        @NotBlank(message = "Le contenu de section est obligatoire")
        String sectionBody,
        @NotNull(message = "La note de pied de page ne doit pas être null")
        String footerNote
) {
}
