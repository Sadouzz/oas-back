package sn.oas.facturation.features.fiscal.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import sn.oas.facturation.features.fiscal.data.entity.FiscalConfiguration;
import sn.oas.facturation.features.fiscal.dto.FiscalConfigurationRequest;
import sn.oas.facturation.features.fiscal.repository.FiscalConfigurationRepository;
import sn.oas.facturation.shared.exception.BadRequestException;

@ExtendWith(MockitoExtension.class)
class FiscalConfigurationServiceTest {

    @Mock FiscalConfigurationRepository repository;
    private FiscalConfigurationService service;

    @BeforeEach
    void setUp() {
        service = new FiscalConfigurationService(repository);
    }

    @Test
    void arronditLesCalculsAuCentimeAvecLaRegleHalfUp() {
        assertEquals(new BigDecimal("0.01"), service.calculateRate(new BigDecimal("0.05"), new BigDecimal("10")));
        assertEquals(new BigDecimal("0.00"), service.calculateRate(BigDecimal.ZERO, new BigDecimal("18")));
        assertEquals(new BigDecimal("123.46"), service.calculateRate(new BigDecimal("685.90"), new BigDecimal("18")));
    }

    @Test
    void accepteLesBornesDeTauxEtNormaliseLeStockageAQuatreDecimales() {
        FiscalConfiguration current = new FiscalConfiguration();
        when(repository.findById(1L)).thenReturn(Optional.of(current));
        when(repository.save(any(FiscalConfiguration.class))).thenAnswer(inv -> inv.getArgument(0));

        FiscalConfiguration result = service.update(new FiscalConfigurationRequest(
                new BigDecimal("0"), new BigDecimal("100")));

        assertEquals(new BigDecimal("0.0000"), result.getTvaRate());
        assertEquals(new BigDecimal("100.0000"), result.getTimbreFiscalRate());
    }

    @Test
    void refuseUnTauxSuperieurAcentAvantLaNormalisation() {
        assertThrows(BadRequestException.class, () -> service.update(new FiscalConfigurationRequest(
                new BigDecimal("18.123456"), new BigDecimal("100.0001"))));

        verify(repository, never()).findById(1L);
        verify(repository, never()).save(any(FiscalConfiguration.class));
    }

    @Test
    void refuseLesTauxManquantsOuNegatifsAvantTouteLectureDeConfiguration() {
        assertThrows(BadRequestException.class, () -> service.update(new FiscalConfigurationRequest(
                null, BigDecimal.ONE)));
        assertThrows(BadRequestException.class, () -> service.update(new FiscalConfigurationRequest(
                new BigDecimal("-0.01"), BigDecimal.ONE)));
        assertThrows(BadRequestException.class, () -> service.update(new FiscalConfigurationRequest(
                BigDecimal.ONE, null)));
        assertThrows(BadRequestException.class, () -> service.update(new FiscalConfigurationRequest(
                BigDecimal.ONE, new BigDecimal("-0.01"))));

        verify(repository, never()).findById(1L);
        verify(repository, never()).save(any(FiscalConfiguration.class));
    }

    @Test
    void normaliseLesTauxValidesAuFormatDeLaBase() {
        FiscalConfiguration current = new FiscalConfiguration();
        when(repository.findById(1L)).thenReturn(Optional.of(current));
        when(repository.save(any(FiscalConfiguration.class))).thenAnswer(inv -> inv.getArgument(0));

        FiscalConfiguration result = service.update(new FiscalConfigurationRequest(
                new BigDecimal("18.123456"), new BigDecimal("1.00555")));

        assertEquals(new BigDecimal("18.1235"), result.getTvaRate());
        assertEquals(new BigDecimal("1.0056"), result.getTimbreFiscalRate());
    }

    @Test
    void creeUneConfigurationParDefautAbsente() {
        when(repository.findById(1L)).thenReturn(Optional.empty());
        when(repository.save(any(FiscalConfiguration.class))).thenAnswer(inv -> inv.getArgument(0));

        FiscalConfiguration result = service.getCurrent();

        assertEquals(1L, result.getId());
        assertEquals(new BigDecimal("18.0000"), result.getTvaRate());
        assertEquals(new BigDecimal("1.0000"), result.getTimbreFiscalRate());
        verify(repository).save(result);
    }
}
