package sn.oas.facturation.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.Locale;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class TestDatabaseSchemaIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void createsTablesForOrdinalEnumsAndTheirForeignKeys() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metadata = connection.getMetaData();

            assertTableExists(metadata, connection, "devis_previsionnels");
            assertTableExists(metadata, connection, "marketplace_demandes");
            assertForeignKeyExists(metadata, connection, "fiches_atelier", "devis_previsionnels");
        }
    }

    private static void assertTableExists(
            DatabaseMetaData metadata,
            Connection connection,
            String tableName) throws Exception {
        try (ResultSet tables = metadata.getTables(
                connection.getCatalog(), null, tableName.toUpperCase(Locale.ROOT), new String[] {"TABLE"})) {
            assertTrue(tables.next(), () -> "Expected test schema table " + tableName);
        }
    }

    private static void assertForeignKeyExists(
            DatabaseMetaData metadata,
            Connection connection,
            String sourceTable,
            String targetTable) throws Exception {
        try (ResultSet keys = metadata.getImportedKeys(
                connection.getCatalog(), null, sourceTable.toUpperCase(Locale.ROOT))) {
            boolean found = false;
            while (keys.next()) {
                if (targetTable.equalsIgnoreCase(keys.getString("PKTABLE_NAME"))) {
                    found = true;
                    break;
                }
            }
            assertTrue(found, () -> "Expected foreign key from " + sourceTable + " to " + targetTable);
        }
    }
}
