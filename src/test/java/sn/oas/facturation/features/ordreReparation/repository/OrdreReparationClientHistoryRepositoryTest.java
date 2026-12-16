package sn.oas.facturation.features.ordreReparation.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.ordreReparation.data.enums.StatutOrdreReparation;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class OrdreReparationClientHistoryRepositoryTest {

    @Autowired
    private OrdreReparationRepository ordreReparationRepository;

    @Test
    void clientHistoryQueryReturnsAnEmptyPageForClientWithoutOrders() {
        var page = ordreReparationRepository.findClientHistoryPage(Long.MAX_VALUE, PageRequest.of(0, 8));

        assertTrue(page.isEmpty());
        assertTrue(page.isFirst());
    }

    @Autowired
    private UserRepository userRepository;

    @Test
    void garageUserQueriesReturnNoUsersForAnUnknownGarage() {
        var page = PageRequest.of(0, 8);
        assertTrue(userRepository.findGarageAgents(Long.MAX_VALUE, page).isEmpty());
        assertTrue(userRepository.searchGarageAgents(Long.MAX_VALUE, "agent", page).isEmpty());
    }

    @Autowired
    private sn.oas.facturation.features.piecedetache.repository.PieceDetacheRepository pieces;

    @Test
    void inventoryQueryReturnsNoPartsForAnUnknownGarage() {
        assertTrue(pieces.rechercherInventaire(Long.MAX_VALUE, false, "%", PageRequest.of(0, 10)).isEmpty());
    }

    @Test
    void technicianAssignmentQueriesReturnNoOrdersForAnUnknownTechnician() {
        var page = PageRequest.of(0, 8);
        assertTrue(ordreReparationRepository.findByTechnicienAssigne(Long.MAX_VALUE, page).isEmpty());
        assertTrue(ordreReparationRepository.searchByTechnicienAssigne(Long.MAX_VALUE, "OR", page).isEmpty());
        assertEquals(0, ordreReparationRepository.countByTechnicienAssigneAndStatutIn(
                Long.MAX_VALUE, List.of(StatutOrdreReparation.ORDRE_DE_TRAVAIL)));
    }
}
