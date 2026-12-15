package sn.oas.facturation.shared.documentNumber;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.shared.tenant.GarageContextResolver;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocumentNumberGeneratorServiceTest {

    private final GarageContextResolver garageContext = mock(GarageContextResolver.class);
    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final DocumentNumberGeneratorService service = new DocumentNumberGeneratorService(garageContext, jdbcTemplate);

    @Test
    void formatsTheAllocatedNumberWithTheGaragePrefixTypeAndYear() {
        Garage garage = Garage.builder().prefixe("OAS").build();
        garage.setId(7L);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(34L);

        String number = service.generateNextNumber(garage, DocumentType.FC);

        assertEquals("OAS-FC-" + java.time.Year.now().getValue() + "-0034", number);
        verify(jdbcTemplate).queryForObject(contains("ON CONFLICT"), eq(Long.class), any(Object[].class));
    }

    @Test
    void refusesToAllocateWhenNoGaragePrefixCanBeResolved() {
        when(garageContext.resolveCurrentGarage()).thenReturn(null);

        assertThrows(IllegalArgumentException.class, () -> service.generateNextNumber(null, DocumentType.RE));
        verifyNoInteractions(jdbcTemplate);
    }
}
