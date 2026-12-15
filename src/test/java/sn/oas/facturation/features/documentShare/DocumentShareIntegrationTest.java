package sn.oas.facturation.features.documentShare;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DocumentShareIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired DocumentShareRepository repository;
    @Autowired PasswordEncoder encoder;

    @Test
    void verifieSansSessionPuisInterditLaReutilisation() throws Exception {
        String token = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8)));
        byte[] pdf = "%PDF-1.4\n%%EOF".getBytes(StandardCharsets.US_ASCII);
        repository.saveAndFlush(DocumentShare.builder().tokenHash(hash).garageId(1L)
                .documentId(7L).documentType("FACTURE").proofHash(encoder.encode("221771234567:123456"))
                .expiresAt(Instant.now().plusSeconds(60)).pdf(pdf).build());

        try {
            var verification = """
                    {"token":"%s","telephone":"77 123 45 67","code":"%s"}
                    """;
            mvc.perform(post("/api/document-shares/verification").contentType(MediaType.APPLICATION_JSON)
                    .content(verification.formatted(token, "654321")))
                    .andExpect(status().isForbidden()).andExpect(content().string(""));
            mvc.perform(post("/api/document-shares/verification").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"token\":\"%s\",\"telephone\":\"77 000 00 00\",\"code\":\"123456\"}".formatted(token)))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/document-shares/verification").contentType(MediaType.APPLICATION_JSON)
                    .content(verification.formatted(token, "123456")))
                    .andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF))
                    .andExpect(header().string("Cache-Control", "no-store")).andExpect(content().bytes(pdf));
            mvc.perform(post("/api/document-shares/verification").contentType(MediaType.APPLICATION_JSON)
                    .content(verification.formatted(token, "123456")))
                    .andExpect(status().isForbidden());
        } finally {
            repository.deleteById(hash);
        }
    }

    @Test
    void unLienExpireEtUnCodeNonNumeriqueNeLivrentJamaisLePdf() throws Exception {
        String token = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
        String hash = hash(token);
        byte[] pdf = "%PDF-1.4\\nsecret\\n%%EOF".getBytes(StandardCharsets.US_ASCII);
        repository.saveAndFlush(DocumentShare.builder().tokenHash(hash).garageId(1L)
                .documentId(8L).documentType("FACTURE").proofHash(encoder.encode("221771234567:123456"))
                .expiresAt(Instant.now().minusSeconds(1)).pdf(pdf).build());
        try {
            mvc.perform(post("/api/document-shares/verification").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"token\":\"%s\",\"telephone\":\"771234567\",\"code\":\"123456\"}".formatted(token)))
                    .andExpect(status().isForbidden()).andExpect(content().string(""));
        } finally {
            repository.deleteById(hash);
        }

        String secondToken = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
        String secondHash = hash(secondToken);
        repository.saveAndFlush(DocumentShare.builder().tokenHash(secondHash).garageId(1L)
                .documentId(9L).documentType("FACTURE").proofHash(encoder.encode("221771234567:123456"))
                .expiresAt(Instant.now().plusSeconds(60)).pdf(pdf).build());
        try {
            mvc.perform(post("/api/document-shares/verification").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"token\":\"%s\",\"telephone\":\"771234567\",\"code\":\"12AB56\"}".formatted(secondToken)))
                    .andExpect(status().isForbidden()).andExpect(content().string(""));
            org.junit.jupiter.api.Assertions.assertEquals(1, repository.findById(secondHash).orElseThrow().getAttempts());
        } finally {
            repository.deleteById(secondHash);
        }
    }

    @Test
    void cinqErreursOtpVerrouillentLeLienEtLeConserventSansRendreLeDocument() throws Exception {
        String token = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
        String hash = hash(token);
        byte[] pdf = "%PDF-1.4\\n%%EOF".getBytes(StandardCharsets.US_ASCII);
        repository.saveAndFlush(DocumentShare.builder().tokenHash(hash).garageId(1L)
                .documentId(10L).documentType("FACTURE").proofHash(encoder.encode("221771234567:123456"))
                .expiresAt(Instant.now().plusSeconds(60)).pdf(pdf).build());
        try {
            String invalid = "{\"token\":\"%s\",\"telephone\":\"771234567\",\"code\":\"999999\"}".formatted(token);
            for (int i = 0; i < 5; i++) {
                mvc.perform(post("/api/document-shares/verification").contentType(MediaType.APPLICATION_JSON)
                        .content(invalid)).andExpect(status().isForbidden());
            }
            String valid = "{\"token\":\"%s\",\"telephone\":\"771234567\",\"code\":\"123456\"}".formatted(token);
            mvc.perform(post("/api/document-shares/verification").contentType(MediaType.APPLICATION_JSON)
                    .content(valid)).andExpect(status().isForbidden()).andExpect(content().string(""));
            org.junit.jupiter.api.Assertions.assertEquals(5, repository.findById(hash).orElseThrow().getAttempts());
        } finally {
            repository.deleteById(hash);
        }
    }

    @Test
    void laCreationDuLienExigeUneSessionAgent() throws Exception {
        mvc.perform(post("/api/document-shares/factures/7")).andExpect(status().is4xxClientError());
    }

    private static String hash(String token) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8)));
    }
}
