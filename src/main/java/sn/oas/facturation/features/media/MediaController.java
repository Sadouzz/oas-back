package sn.oas.facturation.features.media;

import com.cloudinary.Cloudinary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.oas.facturation.features.media.dto.MediaSignatureResponse;
import sn.oas.facturation.security.RoleAuthorities;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/media")
@RequiredArgsConstructor
@Tag(name = "Médias", description = "Signature d'upload Cloudinary — le fichier part directement du client vers Cloudinary, jamais par ce serveur")
public class MediaController {

    private static final long MAX_DOCUMENT_SIZE_BYTES = 10L * 1024 * 1024;
    private static final long MAX_VIDEO_SIZE_BYTES = 100L * 1024 * 1024;
    private static final String MEDIA_FORMATS = "jpg,jpeg,png,webp,gif,mp4,mov,webm,avi";
    private static final String DOCUMENT_FORMATS = "jpg,jpeg,png,webp,pdf,docx,txt,xlsx";
    private static final String TEMPLATE_IMAGE_FORMATS = "jpg,jpeg,png";

    private final Cloudinary cloudinary;

    @Value("${app.cloudinary.cloud-name}")
    private String cloudName;

    @Value("${app.cloudinary.api-key}")
    private String apiKey;

    /**
     * Dossier autorisé : lettres/chiffres/-/_ par segment, séparés par "/". Rejette ".." et les caractères
     * spéciaux pour éviter qu'un dossier forgé sorte de l'arborescence "oas/...".
     */
    private static final String FOLDER_PATTERN = "^[A-Za-z0-9_-]+(/[A-Za-z0-9_-]+)*$";

    @GetMapping("/signature")
    @PreAuthorize("hasAnyRole('AGENT', 'SUPER_AGENT', 'MASTER', 'CHEF_ATELIER', 'AGENT_MAGASIN', 'TECHNICIEN')")
    @Operation(summary = "Génère une signature d'upload Cloudinary de courte durée pour un dossier donné")
    public ResponseEntity<?> getSignature(@RequestParam(required = false) String folder, Authentication authentication) {
        String requestedFolder = folder == null || folder.isBlank() ? "oas/temp" : folder;
        String safeFolder = sanitizeFolder(requestedFolder);
        if (folder != null && safeFolder == null) {
            return ResponseEntity.badRequest().body("Dossier invalide.");
        }
        if (!isAllowedFolder(safeFolder, authentication)) {
            throw new AccessDeniedException("Ce dossier d'upload n'est pas autorisé pour ce rôle.");
        }

        long timestamp = System.currentTimeMillis() / 1000L;

        Map<String, Object> paramsToSign = new HashMap<>();
        paramsToSign.put("timestamp", timestamp);
        String allowedFormats = allowedFormatsForFolder(safeFolder);
        paramsToSign.put("allowed_formats", allowedFormats);
        if (safeFolder != null) {
            paramsToSign.put("folder", safeFolder);
        }

        String signature = cloudinary.apiSignRequest(paramsToSign, cloudinary.config.apiSecret);

        return ResponseEntity.ok(new MediaSignatureResponse(
                signature, timestamp, apiKey, cloudName, safeFolder, allowedFormats,
                maxFileSizeBytesForFolder(safeFolder)));
    }

    private long maxFileSizeBytesForFolder(String folder) {
        return "oas/temp".equals(folder) ? MAX_VIDEO_SIZE_BYTES : MAX_DOCUMENT_SIZE_BYTES;
    }

    private String allowedFormatsForFolder(String folder) {
        if ("oas/pdf-templates".equals(folder)) return TEMPLATE_IMAGE_FORMATS;
        if ("oas/ordres-reparation/diagnostic".equals(folder)) return "jpg,jpeg,png,webp,pdf";
        if (isInsideFolder(folder, "oas/ordres-travail")) return DOCUMENT_FORMATS;
        return MEDIA_FORMATS;
    }

    private boolean isInsideFolder(String folder, String allowedRoot) {
        return folder != null && (folder.equals(allowedRoot) || folder.startsWith(allowedRoot + "/"));
    }

    private boolean isAllowedFolder(String folder, Authentication authentication) {
        if (folder == null || authentication == null) return false;
        boolean technician = RoleAuthorities.hasRole(authentication, "TECHNICIEN");
        boolean staff = RoleAuthorities.hasAnyRole(authentication,
                List.of("AGENT", "SUPER_AGENT", "MASTER", "CHEF_ATELIER", "AGENT_MAGASIN"));
        if ("oas/temp".equals(folder)) return technician || staff;
        if ("oas/ordres-reparation/diagnostic".equals(folder)) return technician || staff;
        if (isInsideFolder(folder, "oas/ordres-travail")) return technician || staff;
        if (isInsideFolder(folder, "oas/ordres-reparation")) return technician || staff;
        return "oas/pdf-templates".equals(folder)
                && RoleAuthorities.hasAnyRole(authentication, List.of("SUPER_AGENT", "MASTER"));
    }

    private String sanitizeFolder(String folder) {
        if (folder == null || folder.isBlank()) return null;
        String trimmed = folder.trim().replaceAll("^/+", "").replaceAll("/+$", "");
        if (!trimmed.matches(FOLDER_PATTERN)) return null;
        return trimmed;
    }
}
