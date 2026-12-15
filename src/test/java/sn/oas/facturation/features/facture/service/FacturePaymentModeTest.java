package sn.oas.facturation.features.facture.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import sn.oas.facturation.shared.exception.BadRequestException;

class FacturePaymentModeTest {

    @Test
    void normaliseLesAliasHistoriquesEtLesModesTtc() {
        assertEquals(FacturePaymentMode.ESPECE_TTC, FacturePaymentMode.normalize(null));
        assertEquals(FacturePaymentMode.ESPECE_TTC, FacturePaymentMode.normalize(" espece "));
        assertEquals(FacturePaymentMode.CHEQUE_TTC, FacturePaymentMode.normalize("CHEQUE"));
        assertTrue(FacturePaymentMode.appliquerTva(FacturePaymentMode.ESPECE_TTC));
        assertFalse(FacturePaymentMode.isHt(FacturePaymentMode.ESPECE_TTC));
    }

    @Test
    void reconnaitLeRegimeHtEtSesModesDeRecu() {
        assertEquals(FacturePaymentMode.ESPECE_HT, FacturePaymentMode.normalize("espece_ht"));
        assertEquals(FacturePaymentMode.CHEQUE_HT, FacturePaymentMode.normalize("CHEQUE_HT"));
        assertFalse(FacturePaymentMode.appliquerTva(FacturePaymentMode.ESPECE_HT));
        assertTrue(FacturePaymentMode.isHt(FacturePaymentMode.CHEQUE_HT));
        assertEquals("ESPECE", FacturePaymentMode.modeRecuParDefaut(FacturePaymentMode.ESPECE_HT));
        assertEquals("CHEQUE", FacturePaymentMode.modeRecuParDefaut(FacturePaymentMode.CHEQUE_HT));
        assertEquals("WAVE", FacturePaymentMode.modeRecuParDefaut("WAVE"));
    }

    @Test
    void rejetteLesModesInconnusSansLesTraiterCommeTtc() {
        assertThrows(BadRequestException.class, () -> FacturePaymentMode.normalize("CASH"));
        assertThrows(BadRequestException.class, () -> FacturePaymentMode.normalize("ESPECE HT"));
    }
}
