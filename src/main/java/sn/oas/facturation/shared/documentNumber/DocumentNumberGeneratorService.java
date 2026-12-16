package sn.oas.facturation.shared.documentNumber;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.shared.tenant.GarageContextResolver;

import java.time.Year;

@Service
@RequiredArgsConstructor
public class DocumentNumberGeneratorService {

    private final GarageContextResolver garageContextResolver;
    private final JdbcTemplate jdbcTemplate;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String generateNextNumber(DocumentType type) {
        Garage garage = getCurrentGarage();
        return generateNextNumber(garage, type);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String generateNextNumber(Garage garage, DocumentType type) {
        Garage targetGarage = garage;
        if (targetGarage == null) {
            targetGarage = garageContextResolver.resolveCurrentGarage();
        }
        if (targetGarage == null || targetGarage.getPrefixe() == null || targetGarage.getPrefixe().isBlank()) {
            throw new IllegalArgumentException("Garage ou préfixe du garage manquant");
        }
        final Garage finalGarage = targetGarage;

        int currentYear = Year.now().getValue();

        // The pessimistic row lock used previously could not lock a missing sequence row.
        // Atomic upsert protects both first use and concurrent allocations.
        Long allocatedValue = jdbcTemplate.queryForObject("""
                INSERT INTO document_sequences (garage_id, document_type, year, next_value)
                VALUES (?, ?, ?, 2)
                ON CONFLICT (garage_id, document_type, year)
                DO UPDATE SET next_value = document_sequences.next_value + 1
                RETURNING next_value - 1
                """,
                Long.class,
                finalGarage.getId(),
                type.name(),
                currentYear);
        long currentValue = allocatedValue;

        return String.format("%s-%s-%d-%04d", finalGarage.getPrefixe(), type.name(), currentYear, currentValue);
    }

    public Garage getCurrentGarage() {
        return garageContextResolver.resolveCurrentGarage();
    }
}
