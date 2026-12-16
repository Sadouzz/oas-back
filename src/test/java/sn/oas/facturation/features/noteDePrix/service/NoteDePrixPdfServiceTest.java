package sn.oas.facturation.features.noteDePrix.service;

import org.junit.jupiter.api.Test;
import sn.oas.facturation.features.noteDePrix.data.entity.NoteDePrix;
import sn.oas.facturation.shared.exception.BadRequestException;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class NoteDePrixPdfServiceTest {
    @Test
    void genereLesDeuxFormatsEtRefuseUneVarianteInconnue() {
        NoteDePrix note = NoteDePrix.builder().numero("NP-42").build();

        for (String format : new String[]{null, "SANS_ENTETE"}) {
            byte[] pdf = NoteDePrixPdfService.render(note, format);
            assertTrue(pdf.length > 4);
            assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
        }
        assertThrows(BadRequestException.class, () -> NoteDePrixPdfService.render(note, "AUTRE"));
    }
}
