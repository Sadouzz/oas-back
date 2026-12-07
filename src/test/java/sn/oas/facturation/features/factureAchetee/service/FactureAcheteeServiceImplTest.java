package sn.oas.facturation.features.factureAchetee.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;
import sn.oas.facturation.features.factureAchetee.data.entity.FactureAchetee;
import sn.oas.facturation.features.factureAchetee.dto.FactureAcheteeRequest;
import sn.oas.facturation.features.factureAchetee.repository.FactureAcheteeRepository;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.shared.exception.BadRequestException;
import sn.oas.facturation.shared.exception.ResourceNotFoundException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FactureAcheteeServiceImplTest {

    @Mock FactureAcheteeRepository repository;
    @Mock UserRepository userRepository;
    @Mock Cloudinary cloudinary;
    @Mock Uploader uploader;

    @InjectMocks FactureAcheteeServiceImpl service;

    @Test
    void creeListeParMoisEtSupprimeFactureAchetee() {
        when(repository.save(any(FactureAchetee.class))).thenAnswer(inv -> {
            FactureAchetee f = inv.getArgument(0);
            f.setId(10L);
            return f;
        });

        FactureAchetee created = service.create(new FactureAcheteeRequest(
                " TOP PNEUS N°2025/960 ",
                LocalDate.of(2025, 4, 22),
                new BigDecimal("15077")));

        assertEquals(10L, created.getId());
        assertEquals("TOP PNEUS N°2025/960", created.getNumeroFacture());
        assertEquals(new BigDecimal("15077.00"), created.getMontantTva());

        YearMonth avril = YearMonth.of(2025, 4);
        when(repository.findByDateFactureBetweenOrderByDateFactureDescIdDesc(
                avril.atDay(1), avril.atEndOfMonth(), PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(created)));

        var page = service.getByMonth(avril, 0, 10);
        assertEquals(1, page.getTotalElements());

        when(repository.findById(10L)).thenReturn(Optional.of(created));
        service.delete(10L);
        verify(repository).delete(created);
    }

    @Test
    void accepteFactureSansNumero() {
        when(repository.save(any(FactureAchetee.class))).thenAnswer(inv -> inv.getArgument(0));

        FactureAchetee sansNumero = service.create(new FactureAcheteeRequest(
                null, LocalDate.of(2026, 11, 15), new BigDecimal("1500")));
        FactureAchetee numeroVide = service.create(new FactureAcheteeRequest(
                "   ", LocalDate.of(2026, 11, 15), new BigDecimal("1500")));

        assertNull(sansNumero.getNumeroFacture());
        assertNull(numeroVide.getNumeroFacture());
    }

    @Test
    void joindreUnPdfLEnvoieSurCloudinaryEtLeSupprimeAvecLaFacture() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(byte[].class), anyMap())).thenReturn(Map.of(
                "secure_url", "https://res.cloudinary.com/demo/raw/upload/oas/factures-achetees/abc",
                "public_id", "oas/factures-achetees/abc"));
        when(repository.save(any(FactureAchetee.class))).thenAnswer(inv -> inv.getArgument(0));

        byte[] contenu = "%PDF-1.7 contenu".getBytes();
        MockMultipartFile pdf = new MockMultipartFile("pdf", "C:\\scans\\facture-top-pneus.pdf", "application/pdf", contenu);

        FactureAchetee created = service.create(new FactureAcheteeRequest(
                "F-1", LocalDate.of(2026, 11, 15), new BigDecimal("1500")), pdf);

        assertEquals("facture-top-pneus.pdf", created.getPdfNom());
        assertEquals("oas/factures-achetees/abc", created.getPdfPublicId());
        assertEquals((long) contenu.length, created.getPdfTaille());
        verify(uploader).upload(eq(contenu), argThat(m -> "raw".equals(m.get("resource_type"))));

        when(repository.findById(5L)).thenReturn(Optional.of(created));
        service.delete(5L);
        verify(repository).delete(created);
        verify(uploader).destroy(eq("oas/factures-achetees/abc"), argThat(m -> "raw".equals(m.get("resource_type"))));
    }

    @Test
    void refuseUnFichierQuiNEstPasUnPdf() {
        MockMultipartFile image = new MockMultipartFile("pdf", "facture.pdf", "application/pdf", new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2});

        assertThrows(BadRequestException.class, () -> service.create(new FactureAcheteeRequest(
                "F-1", LocalDate.of(2026, 11, 15), new BigDecimal("1500")), image));
        verifyNoInteractions(cloudinary);
        verify(repository, never()).save(any());
    }

    @Test
    void sansPdfJointLeTelechargementEstIntrouvable() {
        FactureAchetee sansPdf = FactureAchetee.builder().id(7L).numeroFacture("F-7").build();
        when(repository.findById(7L)).thenReturn(Optional.of(sansPdf));

        assertThrows(ResourceNotFoundException.class, () -> service.getPdf(7L));
    }

    @Test
    void rejetteDonneesInvalidesOuIdInconnu() {
        assertThrows(BadRequestException.class, () ->
                service.create(new FactureAcheteeRequest(" ", null, BigDecimal.TEN)));
        assertThrows(BadRequestException.class, () ->
                service.create(new FactureAcheteeRequest("F-1", LocalDate.now(), new BigDecimal("-1"))));

        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.delete(99L));
    }
}
