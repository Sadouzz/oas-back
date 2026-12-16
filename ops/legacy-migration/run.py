"""Run the legacy import with private logs and an explicit target."""
import hashlib
import json
import os
import re
import subprocess
import sys
from urllib.parse import urlsplit, parse_qs
from datetime import datetime, timezone
from pathlib import Path

import psycopg
from psycopg import sql
from psycopg.conninfo import conninfo_to_dict, make_conninfo

from migrate_legacy_mysql_dump import DOCUMENT_STAGES, REFERENCE_STAGES

os.umask(0o077)


class MigrationInputError(ValueError):
    pass


def publish_lot_summary(path, stage):
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.startswith("{"):
            continue
        entry = json.loads(line)
        if entry.get("lot") != stage:
            continue
        rejected = entry.get("rejets", [])
        decisions = entry.get("décisions", [])
        count = sum(len(item.get("ids_source", [None])) for item in rejected)
        count += sum(item.get("statut") == "écarté" for item in decisions)
        corrections = sum(item.get("statut") == "corrigé" for item in decisions)
        print(f"{stage} : {count} lignes signalées hors import, {corrections} corrections véhicules.",
              flush=True)


def backend_connection():
    url = os.getenv("BACKEND_JDBC_URL", "")
    if not url.startswith("jdbc:postgresql://"):
        raise MigrationInputError("Le backend ne fournit pas une URL JDBC PostgreSQL reconnue.")
    parsed = urlsplit(url.removeprefix("jdbc:"))
    database = parsed.path.removeprefix("/")
    user = os.getenv("BACKEND_DB_USER", "")
    if not parsed.hostname or not database or not user or "," in parsed.netloc:
        raise MigrationInputError("La connexion PostgreSQL du backend est incomplète ou ambiguë.")
    query = parse_qs(parsed.query)
    allowed = {"sslmode", "currentSchema"}
    if set(query) - allowed or query.get("currentSchema", ["public"]) != ["public"]:
        raise MigrationInputError("Options JDBC spécifiques à vérifier avant l’import.")
    options = {"sslmode": query["sslmode"][0]} if "sslmode" in query else {}
    return make_conninfo(host=parsed.hostname, port=parsed.port or 5432,
                         dbname=database, user=user, password=os.getenv("BACKEND_DB_PASSWORD", ""),
                         **options), database


def main():
    mode = os.environ["MIGRATION_MODE"]
    if mode not in {"rehearsal", "production"}:
        raise MigrationInputError("Mode invalide.")
    dsn, expected = backend_connection()
    garage_id = 1
    if not expected or garage_id <= 0:
        raise MigrationInputError("Cible incomplète.")
    checksum = os.environ["MIGRATION_SHA256"].lower()
    if len(checksum) != 64 or any(c not in "0123456789abcdef" for c in checksum):
        raise MigrationInputError("Empreinte SHA-256 invalide.")
    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%S%fZ")
    root = Path("/private")
    check_only = os.getenv("MIGRATION_CHECK_ONLY", "true") != "false"
    directory = root / f"{mode}-{stamp}"
    directory.mkdir(mode=0o700)
    dump = directory / "legacy.sql"

    print("Contrôle de la cible et du schéma", flush=True)
    with psycopg.connect(dsn) as connection:
        connection.execute("SET TRANSACTION READ ONLY")
        database, recovery = connection.execute(
            "SELECT current_database(), pg_is_in_recovery()"
        ).fetchone()
        if database != expected or recovery:
            raise MigrationInputError("Base inattendue ou en réplication.")
        required = ("garages", "users", "bons_de_commande", "fournisseurs")
        visible = connection.execute(
            "SELECT table_schema, array_agg(table_name::text ORDER BY table_name) "
            "FROM information_schema.tables WHERE table_name = ANY(%s) "
            "GROUP BY table_schema ORDER BY table_schema", (list(required),)
        ).fetchall()
        choices = [schema for schema, tables in visible if set(tables) == set(required)]
        if len(choices) != 1 or not re.fullmatch(r"[a-z_][a-z0-9_]*", choices[0]):
            found = set().union(*(set(tables) for _, tables in visible))
            missing = ", ".join(sorted(set(required) - found)) or "aucune"
            catalog = connection.execute(
                "SELECT count(*) FILTER (WHERE c.relname = ANY(%s)), "
                "count(*) FILTER (WHERE c.relname = ANY(%s) AND has_schema_privilege(n.oid, 'USAGE')),"
                "count(*) FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace "
                "WHERE c.relkind IN ('r','p') AND n.nspname NOT LIKE 'pg_%%' "
                "AND n.nspname <> 'information_schema'", (list(required), list(required))
            ).fetchone()
            print(f"Diagnostic PostgreSQL : {catalog[2]} tables métier au catalogue, "
                  f"{catalog[0]} noms OAS attendus dont {catalog[1]} dans des schémas accessibles.",
                  flush=True)
            access = connection.execute(
                "SELECT c.relname::text, has_table_privilege(c.oid, 'SELECT'), "
                "has_table_privilege(c.oid, 'INSERT') FROM pg_class c "
                "WHERE c.relname = ANY(%s) AND c.relkind IN ('r','p')",
                (list(required),)
            ).fetchall()
            for name in required:
                matches = [row for row in access if row[0] == name]
                print(f"Table {name} : présentes={len(matches)}, "
                      f"lecture={sum(row[1] for row in matches)}, "
                      f"insertion={sum(row[2] for row in matches)}.", flush=True)
            raise MigrationInputError(
                f"Schéma OAS introuvable ou ambigu. Tables attendues absentes : {missing}. "
                f"Schémas complets trouvés : {len(choices)}."
            )
        schema = choices[0]
        connection.execute("SELECT set_config('search_path', %s, true)", (schema,))
        if not connection.execute("SELECT 1 FROM garages WHERE id = %s", (garage_id,)).fetchone():
            raise MigrationInputError("Garage absent.")
        supplier_fk = connection.execute(
            "SELECT conname::text, confrelid = 'fournisseurs'::regclass, "
            "confrelid = to_regclass('fournisseur') FROM pg_constraint "
            "WHERE conrelid = 'bons_de_commande'::regclass AND contype = 'f' "
            "AND conkey = ARRAY[(SELECT attnum FROM pg_attribute "
            "WHERE attrelid = 'bons_de_commande'::regclass AND attname = 'fournisseur_id')]"
        ).fetchall()
        legacy = [name for name, _, old in supplier_fk if old]
        current = [name for name, new, _ in supplier_fk if new]
        if len(legacy) + len(current) != len(supplier_fk) or len(current) > 1 or not supplier_fk:
            raise MigrationInputError("Contraintes fournisseur inattendues.")
        if legacy:
            if connection.execute(
                "SELECT 1 FROM bons_de_commande WHERE fournisseur_id IS NOT NULL LIMIT 1"
            ).fetchone():
                raise MigrationInputError("La clé fournisseur ancienne est utilisée par des bons existants.")
            print("La contrainte fournisseur héritée sera retirée pendant l’import.", flush=True)

    dsn = make_conninfo(dsn, options=f"-csearch_path={schema}")
    os.environ["OAS_PG_DSN"] = dsn
    print("Schéma OAS identifié et garage 1 confirmé", flush=True)
    print("Déchiffrement et vérification du dump historique", flush=True)
    with dump.open("xb") as target:
        subprocess.run(
            ["openssl", "enc", "-d", "-aes-256-cbc", "-pbkdf2", "-iter", "200000",
             "-in", "/migration/facturation_oasdb.sql.enc", "-pass", "env:OAS_LEGACY_DUMP_KEY"],
            stdout=target, stderr=subprocess.DEVNULL, check=True,
        )
    with dump.open("rb") as source:
        digest = hashlib.file_digest(source, "sha256").hexdigest()
    if digest != checksum:
        dump.unlink()
        raise MigrationInputError("Empreinte du dump différente de celle attendue.")

    def run(command, log, env=None):
        path = directory / log
        print(f"Étape : {log}", flush=True)
        try:
            with path.open("xb") as output:
                subprocess.run(command, stdout=output, stderr=subprocess.STDOUT, env=env, check=True)
        except subprocess.CalledProcessError as exc:
            message = path.read_text(encoding="utf-8", errors="replace")[-8192:]
            indication = re.search(r"ERREUR: transfert annulé \(([A-Za-z]+)\)", message)
            cause = f" ({indication[1]})" if indication else ""
            schema_errors = (
                "Tables cibles absentes", "Colonnes requises absentes", "Schéma cible incomplet",
                "Type PostgreSQL incompatible", "Colonnes cibles obligatoires", "Clé primaire id",
                "Contrainte UNIQUE absente", "Clés étrangères cibles absentes", "Séquence/identity absente",
            )
            for line in message.splitlines():
                if any(line.startswith("ERREUR: " + prefix) for prefix in schema_errors):
                    print(line, file=sys.stderr, flush=True)
            print(f"Échec : {log}{cause}, code {exc.returncode}. Dossier privé : {directory.name}",
                  file=sys.stderr, flush=True)
            raise

    base = [sys.executable, "/migration/migrate_legacy_mysql_dump.py", "--dump", str(dump),
            "--garage-id", str(garage_id)]
    run([*base, "--scope-report"], "perimetre.json")
    if check_only:
        run([*base, "--check-target"], "controle-cible.log")
        print(f"Contrôle en lecture seule terminé. Résultats privés : {directory.name}", flush=True)
        return

    options = conninfo_to_dict(dsn)
    # Keep the password out of command arguments.
    pg_env = os.environ.copy()
    if "password" in options:
        pg_env["PGPASSWORD"] = options.pop("password")
    backup = directory / "avant-import.dump"
    run(["pg_dump", "--dbname", make_conninfo(**options), "-Fc", "-f", str(backup)],
        "sauvegarde.log", pg_env)
    run(["pg_restore", "--list", str(backup)], "inventaire-sauvegarde.log")
    if legacy:
        print("Correction de la clé fournisseur", flush=True)
        with psycopg.connect(dsn) as connection:
            connection.execute("LOCK TABLE bons_de_commande IN ACCESS EXCLUSIVE MODE")
            if connection.execute(
                "SELECT 1 FROM bons_de_commande WHERE fournisseur_id IS NOT NULL LIMIT 1"
            ).fetchone():
                raise MigrationInputError("Un bon a été lié à un fournisseur depuis le contrôle.")
            for name in legacy:
                connection.execute(sql.SQL("ALTER TABLE bons_de_commande DROP CONSTRAINT {}")
                                   .format(sql.Identifier(name)))
            if not current:
                connection.execute(
                    "ALTER TABLE bons_de_commande ADD CONSTRAINT fk_bons_de_commande_fournisseurs "
                    "FOREIGN KEY (fournisseur_id) REFERENCES fournisseurs(id)"
                )
    stages = [*REFERENCE_STAGES, *DOCUMENT_STAGES]
    for stage in stages:
        print(f"Exécution du lot {stage}", flush=True)
        run([*base, "--stage", stage, "--apply"], f"{stage}.log")
        publish_lot_summary(directory / f"{stage}.log", stage)
    run([*base, "--stage", stages[-1], "--check-target"], "controle-final.log")
    with psycopg.connect(dsn) as connection:
        connection.execute("SET TRANSACTION READ ONLY")
        results = connection.execute(
            "SELECT source_table, count(*) FROM oas_legacy_reference_map "
            "WHERE garage_id = %s AND source_table NOT LIKE 'lot:%%' "
            "GROUP BY source_table ORDER BY source_table", (garage_id,)
        ).fetchall()
    for table, count in results:
        print(f"{table} : {count} correspondances vérifiées.", flush=True)
    print(f"Contrôle terminé. Résultats privés : {directory.name}", flush=True)


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError as exc:
        print(f"Étape en échec (code {exc.returncode}). Consulter les journaux privés du VPS.",
              file=sys.stderr)
        sys.exit(1)
    except ValueError as exc:
        # Only messages raised by the runner itself are safe to expose.
        if type(exc) is MigrationInputError:
            print(str(exc), file=sys.stderr)
        else:
            print("Migration arrêtée (paramètre invalide).", file=sys.stderr)
        sys.exit(1)
    except Exception as exc:
        # DSNs and signed URLs may appear in exception messages.
        print(f"Migration arrêtée ({type(exc).__name__}).", file=sys.stderr)
        sys.exit(1)
