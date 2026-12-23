package sn.oas.facturation.features.bonDeSortie.service;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import sn.oas.facturation.features.bonDeSortie.data.entity.BonDeSortie;
import sn.oas.facturation.features.bonDeSortie.dto.LigneMainDoeuvreRequest;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationMainDoeuvre;
import sn.oas.facturation.features.facturation.data.enums.StatutFacturation;
import sn.oas.facturation.features.main_doeuvre.data.entity.MainDoeuvre;
import sn.oas.facturation.features.proforma.data.entity.Proforma;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RemiseMainDoeuvreProformaTest {
    private final BonDeSortieServiceImpl service = mock(BonDeSortieServiceImpl.class, CALLS_REAL_METHODS);

    @Test
    void appliqueLaRemiseDeLaLigneSourceEtVerifieLaPrestation() {
        var mo = MainDoeuvre.builder().description("Test 3").build();
        mo.setId(3L);
        var autre = MainDoeuvre.builder().description("Test 1").build();
        autre.setId(1L);
        var ligne = LigneFacturationMainDoeuvre.builder().id(1L).mainDoeuvre(mo)
                .tauxRemise(BigDecimal.valueOf(15)).build();
        var proforma = new Proforma();
        proforma.setStatut(StatutFacturation.ACCEPTE);
        proforma.setLignesFacturationMainDoeuvres(List.of(ligne));
        var bon = BonDeSortie.builder().proforma(proforma).build();
        var request = new LigneMainDoeuvreRequest(3L, 1, 1, 10000.0, null, 0.0, null, 1L, null);
        assertEquals(BigDecimal.valueOf(15), service.tauxRemiseMainDoeuvre(bon, mo, request));
        assertThrows(IllegalArgumentException.class, () -> service.tauxRemiseMainDoeuvre(bon, autre, request));
    }

    @Test
    void refuseUneRemiseHorsIntervalleSansSource() {
        var request = new LigneMainDoeuvreRequest(3L, 1, 1, 10000.0, null, 101.0, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> service.tauxRemiseMainDoeuvre(
                new BonDeSortie(), new MainDoeuvre(), request));
    }
}
