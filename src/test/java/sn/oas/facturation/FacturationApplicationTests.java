package sn.oas.facturation;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class FacturationApplicationTests {

    @Test
    void contextLoadsWithIsolatedTestProfile() {
        // The test profile uses an in-memory H2 database; never load the local .env here.
    }
}
