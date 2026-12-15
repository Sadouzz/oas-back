package sn.oas.facturation.features.documentShare;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import sn.oas.facturation.features.facturation.data.entity.Facturation;
import sn.oas.facturation.features.facture.service.FactureService;
import sn.oas.facturation.features.noteDePrix.service.NoteDePrixService;
import sn.oas.facturation.shared.exception.BadRequestException;
import sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService;
import org.springframework.security.access.AccessDeniedException;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Locale;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

@Service
@RequiredArgsConstructor
public class DocumentShareService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final FactureService factureService;
    private final NoteDePrixService noteService;
    private final PasswordEncoder passwordEncoder;
    private final DocumentShareRepository repository;
    private final DocumentNumberGeneratorService documentNumbers;

    record Partage(String token, String code, String telephone) {}

    @Transactional
    public Partage creer(boolean facture, Long id) {
        Facturation document = facture ? factureService.getById(id) : noteService.getNoteDePrix(id);
        var garage = documentNumbers.getCurrentGarage();
        if (garage == null || document.getGarage() == null || !garage.getId().equals(document.getGarage().getId())) {
            throw new AccessDeniedException("Ce document n’appartient pas au garage actif.");
        }
        var client = document.getClient();
        if (client == null && document.getOrdreReparation() != null) {
            client = document.getOrdreReparation().getClient();
        }
        if (client == null && document.getVehicule() != null) client = document.getVehicule().getClient();
        String telephone = normaliser(client == null ? null : client.getPhone());
        if (telephone.length() < 10 || telephone.length() > 15) {
            throw new BadRequestException("Le document doit avoir un numéro client valide.");
        }
        byte[] secret = new byte[32];
        RANDOM.nextBytes(secret);
        String token = HexFormat.of().formatHex(secret);
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        byte[] pdf = facture ? factureService.generatePdf(id, "AVEC_ENTETE") : noteService.genererPdf(id, "AVEC_ENTETE");
        repository.save(DocumentShare.builder().tokenHash(hash(token)).garageId(document.getGarage().getId())
                .documentId(id).documentType(facture ? "FACTURE" : "NOTE_DE_PRIX")
                .proofHash(passwordEncoder.encode(telephone + ":" + code))
                .expiresAt(Instant.now().plus(24, ChronoUnit.HOURS)).pdf(pdf).build());
        return new Partage(token, code, telephone);
    }

    @Transactional
    public byte[] verifier(String token, String telephone, String code) {
        if (token == null || !token.matches("[a-f0-9]{64}")) return null;
        var partage = repository.verrouiller(hash(token)).orElse(null);
        if (partage == null || partage.getAttempts() >= 5 || !partage.getExpiresAt().isAfter(Instant.now())) return null;
        partage.setAttempts(partage.getAttempts() + 1);
        if (telephone == null || telephone.length() > 40 || code == null || !code.matches("[0-9]{6}")
                || !passwordEncoder.matches(normaliser(telephone) + ":" + code, partage.getProofHash())) return null;
        byte[] pdf = partage.getPdf();
        repository.delete(partage);
        return pdf;
    }

    @Scheduled(fixedDelay = 3600000)
    @Transactional
    public void purger() {
        repository.purger(Instant.now());
    }

    private static String normaliser(String telephone) {
        if (telephone == null) return "";
        String chiffres = telephone.replaceAll("[^0-9]", "");
        if (chiffres.startsWith("00")) chiffres = chiffres.substring(2);
        return chiffres.length() == 9 ? "221" + chiffres : chiffres;
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
