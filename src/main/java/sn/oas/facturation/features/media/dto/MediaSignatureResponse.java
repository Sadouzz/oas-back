package sn.oas.facturation.features.media.dto;

public record MediaSignatureResponse(
        String signature,
        long timestamp,
        String apiKey,
        String cloudName,
        String folder,
        String allowedFormats,
        long maxFileSizeBytes
) {}
