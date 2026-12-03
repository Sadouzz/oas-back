package sn.oas.facturation.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Vide une seule fois toutes les tables de la base PostgreSQL (local et serveur)
 * au démarrage, tout en conservant uniquement les agents, leurs comptes users et leurs garages.
 */
@Component
@Profile("!test")
@Order(10)
@RequiredArgsConstructor
@Slf4j
public class DatabaseResetKeepAgentsRunner implements ApplicationRunner {

    private static final String MARKER_ID = "20261203_reset_keep_agents_only_v2";

    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS schema_maintenance_runs (
                    id VARCHAR(120) PRIMARY KEY,
                    executed_at TIMESTAMP NOT NULL DEFAULT NOW()
                )
                """);

        Integer alreadyExecuted = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM schema_maintenance_runs WHERE id = ?",
                Integer.class,
                MARKER_ID);
        if (alreadyExecuted != null && alreadyExecuted > 0) {
            return;
        }

        List<String> tablesToTruncate = jdbcTemplate.queryForList("""
                SELECT tablename
                FROM pg_tables
                WHERE schemaname = 'public'
                  AND tablename NOT IN ('agents', 'users', 'garages', 'schema_maintenance_runs')
                ORDER BY tablename
                """, String.class);

        if (!tablesToTruncate.isEmpty()) {
            String joinedTables = tablesToTruncate.stream()
                    .map(t -> "\"" + t.replace("\"", "\"\"") + "\"")
                    .collect(Collectors.joining(", "));
            jdbcTemplate.execute("TRUNCATE TABLE " + joinedTables + " RESTART IDENTITY CASCADE");
        }

        int deletedUsers = jdbcTemplate.update("DELETE FROM users WHERE id NOT IN (SELECT id FROM agents)");
        jdbcTemplate.execute("""
                SELECT setval(
                    pg_get_serial_sequence('users', 'id'),
                    COALESCE((SELECT MAX(id) FROM users), 1),
                    (SELECT COUNT(*) > 0 FROM users)
                )
                """);

        jdbcTemplate.update("INSERT INTO schema_maintenance_runs (id) VALUES (?)", MARKER_ID);

        Integer remainingAgents = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM agents", Integer.class);
        log.warn("Réinitialisation BD terminée ({}) : {} table(s) vidée(s), {} utilisateur(s) non-agent supprimé(s), {} agent(s) conservé(s).",
                MARKER_ID, tablesToTruncate.size(), deletedUsers, remainingAgents);
    }
}
