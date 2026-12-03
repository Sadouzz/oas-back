-- Vide toute la base PostgreSQL en conservant uniquement les agents, leurs lignes users et leurs garages.
-- Exécuté automatiquement une seule fois au démarrage par DatabaseResetKeepAgentsRunner.

CREATE TABLE IF NOT EXISTS schema_maintenance_runs (
    id VARCHAR(120) PRIMARY KEY,
    executed_at TIMESTAMP NOT NULL DEFAULT NOW()
);

DO $$
DECLARE
    tables_list TEXT;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM schema_maintenance_runs WHERE id = '20261203_reset_keep_agents_only') THEN
        SELECT string_agg(quote_ident(tablename), ', ' ORDER BY tablename)
        INTO tables_list
        FROM pg_tables
        WHERE schemaname = 'public'
          AND tablename NOT IN ('agents', 'users', 'garages', 'schema_maintenance_runs');

        IF tables_list IS NOT NULL THEN
            EXECUTE 'TRUNCATE TABLE ' || tables_list || ' RESTART IDENTITY CASCADE';
        END IF;

        DELETE FROM users WHERE id NOT IN (SELECT id FROM agents);

        PERFORM setval(
            pg_get_serial_sequence('users', 'id'),
            COALESCE((SELECT MAX(id) FROM users), 1),
            (SELECT COUNT(*) > 0 FROM users)
        );

        INSERT INTO schema_maintenance_runs (id) VALUES ('20261203_reset_keep_agents_only');
    END IF;
END $$;
