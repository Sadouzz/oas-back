package sn.oas.facturation.shared.documentNumber;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.repository.GarageRepository;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Run against PostgreSQL with -Doas.test.postgres=true; H2 does not implement ON CONFLICT ... RETURNING. */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfSystemProperty(named = "oas.test.postgres", matches = "true")
class DocumentNumberGeneratorConcurrencyIntegrationTest {

    @Autowired DocumentNumberGeneratorService generator;
    @Autowired GarageRepository garageRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void alloueDesNumerosUniquesQuandLaSequenceDuGarageNexistePasEncore() throws Exception {
        Garage garage = garageRepository.saveAndFlush(Garage.builder().nom("Garage concurrence séquence")
                .localite("Dakar").prefixe("SEQCC").build());
        int threads = 8;
        int perThread = 8;
        var pool = Executors.newFixedThreadPool(threads);
        var start = new CountDownLatch(1);
        List<java.util.concurrent.Future<List<String>>> futures = new ArrayList<>();

        try {
            for (int thread = 0; thread < threads; thread++) {
                futures.add(pool.submit(() -> {
                    assertTrue(start.await(10, TimeUnit.SECONDS));
                    List<String> numbers = new ArrayList<>();
                    for (int i = 0; i < perThread; i++) {
                        numbers.add(generator.generateNextNumber(garage, DocumentType.FC));
                    }
                    return numbers;
                }));
            }
            start.countDown();
            List<String> allocated = new ArrayList<>();
            for (var future : futures) allocated.addAll(future.get(30, TimeUnit.SECONDS));

            assertEquals(threads * perThread, allocated.size());
            assertEquals(allocated.size(), new HashSet<>(allocated).size(), "Deux transactions ne doivent jamais recevoir le même numéro.");
            assertEquals((long) threads * perThread, jdbcTemplate.queryForObject(
                    "SELECT next_value - 1 FROM document_sequences WHERE garage_id = ? AND document_type = ? AND year = ?",
                    Long.class, garage.getId(), DocumentType.FC.name(), java.time.Year.now().getValue()));
            assertTrue(allocated.stream().allMatch(number -> number.startsWith("SEQCC-FC-")));
        } finally {
            pool.shutdownNow();
            jdbcTemplate.update("DELETE FROM document_sequences WHERE garage_id = ?", garage.getId());
            garageRepository.delete(garage);
        }
    }
}
