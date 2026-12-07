package sn.oas.facturation.shared.schema;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Réinitialise la base en conservant uniquement les agents, leurs comptes users et leurs garages.
 * <p>
 * S'exécute <b>avant</b> que Hibernate ne mette à jour le schéma (voir {@link PreparationSchemaConfig}) :
 * les autres tables ne sont pas vidées mais supprimées, pour que Hibernate les recrée exactement
 * d'après les entités actuelles (colonnes, contraintes NOT NULL, CHECK d'enums), sans colonnes historiques.
 * <p>
 * Déclenchement : {@code app.database.reinitialisation} (variable d'environnement
 * {@code APP_DATABASE_REINITIALISATION}) porte un identifiant. Chaque identifiant n'est exécuté qu'une
 * seule fois par base (table {@code schema_maintenance_runs}) ; pour relancer, changer l'identifiant.
 * Sans valeur, rien n'est fait. Les bases locales (localhost) ne sont jamais réinitialisées.
 */
@Component(ReinitialisationBase.BEAN)
@Slf4j
public class ReinitialisationBase {

    static final String BEAN = "reinitialisationBase";
    static final String PROPRIETE = "app.database.reinitialisation";

    /** Tables conservées : agents (héritage JOINED de users) et leurs garages. */
    private static final List<String> TABLES_CONSERVEES =
            List.of("agents", "users", "garages", "schema_maintenance_runs");

    public ReinitialisationBase(DataSource dataSource, Environment environment) {
        /* Réinitialisation automatique désactivée
        String identifiant = environment.getProperty(PROPRIETE, "").trim();
        if (identifiant.isEmpty() || !estPostgresDistante(dataSource)) {
            return;
        }
        // Une seule transaction : en cas d'échec, la base reste intacte.
        new TransactionTemplate(new DataSourceTransactionManager(dataSource)).executeWithoutResult(
                status -> reinitialiser(new JdbcTemplate(dataSource), "reinitialisation_" + identifiant));
        */
    }

    private void reinitialiser(JdbcTemplate jdbc, String marqueur) {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS schema_maintenance_runs (
                    id VARCHAR(120) PRIMARY KEY,
                    executed_at TIMESTAMP NOT NULL DEFAULT NOW()
                )
                """);
        Integer dejaFait = jdbc.queryForObject(
                "SELECT COUNT(*) FROM schema_maintenance_runs WHERE id = ?", Integer.class, marqueur);
        if (dejaFait != null && dejaFait > 0) {
            return;
        }

        String conservees = TABLES_CONSERVEES.stream().map(t -> "'" + t + "'").collect(Collectors.joining(", "));
        List<String> tables = jdbc.queryForList("""
                SELECT tablename FROM pg_tables
                WHERE schemaname = current_schema() AND tablename NOT IN (%s)
                ORDER BY tablename
                """.formatted(conservees), String.class);

        StringBuilder sql = new StringBuilder();
        if (!tables.isEmpty()) {
            sql.append("DROP TABLE IF EXISTS ")
                    .append(tables.stream().map(ReinitialisationBase::identifiant).collect(Collectors.joining(", ")))
                    .append(" CASCADE;\n");
        }
        // Séquences autonomes (ex. facturation_seq) : Hibernate les recrée à 1.
        sql.append("""
                DO $$
                DECLARE s record;
                BEGIN
                    FOR s IN SELECT c.relname FROM pg_class c
                             JOIN pg_namespace n ON n.oid = c.relnamespace
                             WHERE c.relkind = 'S' AND n.nspname = current_schema()
                               AND NOT EXISTS (SELECT 1 FROM pg_depend d JOIN pg_class t ON t.oid = d.refobjid
                                               WHERE d.objid = c.oid AND d.deptype IN ('a', 'i')
                                                 AND t.relname IN (%s)) LOOP
                        EXECUTE format('DROP SEQUENCE IF EXISTS %%I CASCADE', s.relname);
                    END LOOP;
                END $$;
                DELETE FROM users WHERE id NOT IN (SELECT id FROM agents);
                SELECT setval(pg_get_serial_sequence('users', 'id'),
                              COALESCE((SELECT MAX(id) FROM users), 1), (SELECT COUNT(*) > 0 FROM users));
                """.formatted(conservees));
        sql.append("INSERT INTO schema_maintenance_runs (id) VALUES ('").append(marqueur.replace("'", "''")).append("');\n");
        jdbc.execute(sql.toString());

        Integer agents = jdbc.queryForObject("SELECT COUNT(*) FROM agents", Integer.class);
        log.warn("Réinitialisation BD ({}) : {} table(s) supprimée(s) puis recréée(s) par Hibernate, {} agent(s) conservé(s).",
                marqueur, tables.size(), agents);
    }

    private static String identifiant(String nom) {
        return "\"" + nom.replace("\"", "\"\"") + "\"";
    }

    private static boolean estPostgresDistante(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection()) {
            String url = String.valueOf(connection.getMetaData().getURL()).toLowerCase();
            boolean locale = url.contains("//localhost") || url.contains("//127.0.0.1") || url.contains("//[::1]");
            if (locale) {
                log.info("Réinitialisation BD ignorée : base locale ({}).", url.split("\\?")[0]);
            }
            return !locale && "PostgreSQL".equalsIgnoreCase(connection.getMetaData().getDatabaseProductName());
        } catch (Exception e) {
            log.warn("Réinitialisation BD : base inaccessible ({}), étape ignorée.", e.getMessage());
            return false;
        }
    }
}
