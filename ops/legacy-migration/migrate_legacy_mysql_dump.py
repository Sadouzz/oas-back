#!/usr/bin/env python3
"""Import only the five legacy tables covered by the MySQL -> PostgreSQL report.

The input is a phpMyAdmin/MariaDB SQL dump. No MySQL server is needed. The
PostgreSQL target is read-only unless --apply is explicitly supplied.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import math
import os
import re
import secrets
import sys
import unicodedata
from collections import Counter
from collections.abc import Iterator
from datetime import datetime, timezone
from decimal import Decimal, InvalidOperation
from pathlib import Path
from typing import Any


SOURCE_TABLES = {"articleauto", "fournisseur", "maindeuvre", "client", "automobile"}
SOURCE_REQUIRED_COLUMNS = {
    "articleauto": {"numAa", "typeAa", "numSerieAa", "refAa", "catAa", "prixGrosAa", "pourcentageAa", "prixVenteAa", "qteAa", "stockMag", "stockAtelier"},
    "fournisseur": {"numFr", "codeFr", "nomFr", "telFr", "emailFr", "adresseFr", "remiseFr"},
    "maindeuvre": {"numMe", "numSerieMe", "designationMe", "catMe", "heureMe", "prixMe"},
    "client": {"numCl", "codeCl", "nomCl", "telCl", "emailCl", "adresseCl", "remiseCl"},
    "automobile": {"numAm", "numImAm", "numCl", "chassisAm", "marqueAm", "modeleAm", "anneeAm", "kmAm"},
}
DESTINATION_TABLES = {
    "pieces_detachees", "fournisseurs", "main_doeuvre", "users", "clients", "vehicules",
}
REFERENCE_TABLES = {"garages", "categories", "categorie_main_doeuvre", "depots"}
LEGACY_PIECE_TYPES = {"pdp": "PDP", "pdg": "PDG", "pds": "PDS", "pdgout": "PDG", "pdpout": "PDP"}
# Defaults for OAS fields that have no equivalent column in the legacy dump.
# Do not use these to hide missing/invalid values in fields that do exist in
# the source; those are reported as blockers or preserved as nullable values.
DEFAULT_PIECE_STATUS = "ACTIF"
DEFAULT_PIECE_MINIMUM_STOCK = 0
DEFAULT_PIECE_DEPOT_ID = None
DEFAULT_PIECE_DELETED = False
DEFAULT_SUPPLIER_ARCHIVED = False
DEFAULT_LABOR_ARCHIVED = False
DEFAULT_CLIENT_TYPE = "CLIENT"
DEFAULT_CLIENT_LAST_NAME = ""
DEFAULT_CLIENT_ENABLED = False
DEFAULT_CLIENT_BUSINESS_TYPE = "PARTICULIER"
DEFAULT_VEHICLE_ACTIVE = True
DEFAULT_VEHICLE_ARCHIVED_BY_CLIENT = False
INSERT_COLUMNS = {
    "pieces_detachees": ("id", "type", "numero_serie", "designation", "categorie_id", "prix_gros", "pourcentage", "prix_unitaire", "qte_reelle", "seuil_minimum", "stock_magasin", "stock_atelier", "statut", "garage_id", "depot_id", "created_at", "updated_at", "deleted"),
    "fournisseurs": ("id", "numero", "code", "nom", "phone", "email", "adresse", "remise", "archived", "garage_id", "created_at", "updated_at"),
    "main_doeuvre": ("id", "numero_serie", "description", "prix", "categorie_id", "nbre_heure", "is_archived", "created_at", "updated_at"),
    "users": ("id", "matricule", "phone", "username", "first_name", "last_name", "email", "password", "type", "enabled", "created_at", "updated_at"),
    "clients": ("id", "code_client", "adresse", "montant_remise", "type_client"),
    "vehicules": ("id", "immatriculation", "client_id", "numero_chassis", "marque", "modele", "annee", "kilometrage", "actif", "archive_par_client", "created_at", "updated_at"),
}
PIECE_ROW_INDEX = {
    "id": 0, "type": 1, "numero_serie": 2, "designation": 3, "categorie_id": 4,
    "prix_gros": 5, "pourcentage": 6, "prix_unitaire": 7, "qte_reelle": 8,
    "stock_magasin": 9, "stock_atelier": 10, "statut": 11, "seuil_minimum": 12,
    "garage_id": 13, "depot_id": 14, "created_at": 15, "updated_at": 16,
    "deleted": 17,
}
INSERT_RE = re.compile(
    r"^[ \t]*INSERT\s+INTO\s+`(?P<table>[^`]+)`\s*\((?P<columns>[^)]*)\)\s*VALUES\s*",
    re.IGNORECASE | re.DOTALL | re.MULTILINE,
)
CREATE_TABLE_RE = re.compile(
    r"^[ \t]*CREATE\s+TABLE\s+(?:IF\s+NOT\s+EXISTS\s+)?`([^`]+)`\s*\((.*?)\)\s*ENGINE=",
    re.I | re.S | re.M,
)


class MigrationError(Exception):
    pass


def _skip_space(source: str, pos: int) -> int:
    while pos < len(source) and source[pos].isspace():
        pos += 1
    return pos


def _read_value(source: str, pos: int) -> tuple[Any, int]:
    pos = _skip_space(source, pos)
    if pos >= len(source):
        raise MigrationError("Valeur SQL tronquée dans le dump.")
    if source[pos] in "'\"":
        quote = source[pos]
        pos += 1
        value: list[str] = []
        escapes = {"0": "\0", "b": "\b", "n": "\n", "r": "\r", "t": "\t", "Z": "\x1a"}
        while pos < len(source):
            char = source[pos]
            if char == "\\":
                pos += 1
                if pos >= len(source):
                    raise MigrationError("Séquence d'échappement SQL tronquée.")
                escaped = source[pos]
                value.append(escapes.get(escaped, escaped))
                pos += 1
            elif char == quote:
                if pos + 1 < len(source) and source[pos + 1] == quote:
                    value.append(quote)
                    pos += 2
                else:
                    return "".join(value), pos + 1
            else:
                value.append(char)
                pos += 1
        raise MigrationError("Chaîne SQL non terminée dans le dump.")

    end = pos
    while end < len(source) and source[end] not in ",)":
        end += 1
    token = source[pos:end].strip()
    upper = token.upper()
    if upper == "NULL":
        return None, end
    if upper in {"TRUE", "FALSE"}:
        return upper == "TRUE", end
    if re.fullmatch(r"[+-]?\d+", token):
        return int(token), end
    if re.fullmatch(r"[+-]?(?:\d+\.\d*|\.\d+)(?:[Ee][+-]?\d+)?|[+-]?\d+[Ee][+-]?\d+", token):
        return float(token), end
    if token == "":
        raise MigrationError("Valeur SQL vide dans le dump.")
    return token, end


def _read_insert_rows(source: str, pos: int) -> tuple[list[tuple[Any, ...]], int]:
    rows: list[tuple[Any, ...]] = []
    pos = _skip_space(source, pos)
    while pos < len(source) and source[pos] == "(":
        pos += 1
        values: list[Any] = []
        while True:
            value, pos = _read_value(source, pos)
            values.append(value)
            pos = _skip_space(source, pos)
            if pos >= len(source):
                raise MigrationError("Tuple SQL tronqué dans le dump.")
            if source[pos] == ",":
                pos += 1
                continue
            if source[pos] == ")":
                pos += 1
                break
            raise MigrationError("Séparateur inattendu dans un tuple SQL.")
        rows.append(tuple(values))
        pos = _skip_space(source, pos)
        if pos < len(source) and source[pos] == ",":
            pos += 1
            pos = _skip_space(source, pos)
            continue
        if pos < len(source) and source[pos] == ";":
            return rows, pos + 1
        raise MigrationError("Fin d'instruction INSERT inattendue dans le dump.")
    raise MigrationError("Instruction INSERT sans ligne de données.")


def _declared_tables(source: str) -> dict[str, list[str]]:
    declared = {}
    for match in CREATE_TABLE_RE.finditer(source):
        table, definition = match.groups()
        declared[table.lower()] = re.findall(r"^\s*`([^`]+)`\s+", definition, re.M)
    return declared


def _dump_inserts(source: str) -> Iterator[tuple[str, list[str], list[tuple[Any, ...]]]]:
    pos = 0
    while match := INSERT_RE.search(source, pos):
        table = match.group("table").lower()
        columns = re.findall(r"`([^`]+)`", match.group("columns"))
        if len(columns) != len(set(columns)):
            raise MigrationError(f"Colonnes répétées dans une instruction INSERT de {table}.")
        rows, pos = _read_insert_rows(source, match.end())
        for row in rows:
            if len(row) != len(columns):
                raise MigrationError(
                    f"{table}: une ligne contient {len(row)} valeurs pour {len(columns)} colonnes."
                )
        yield table, columns, rows


def _inventory_dump(path: Path) -> None:
    source = path.read_text(encoding="utf-8")
    declared = _declared_tables(source)
    if not declared:
        raise MigrationError("Aucune déclaration de table MySQL reconnue dans le dump.")
    counts: Counter[str] = Counter()
    for table, columns, rows in _dump_inserts(source):
        if table not in declared:
            raise MigrationError(f"Instruction INSERT pour une table non déclarée : {table}.")
        if set(columns) - set(declared[table]):
            raise MigrationError(f"Colonnes non déclarées dans un INSERT de {table}.")
        counts[table] += len(rows)
    print(f"Inventaire source : {len(declared)} tables, {sum(counts.values())} lignes.")
    for table, columns in sorted(declared.items()):
        print(f"  {table}: {counts[table]} lignes | {', '.join(columns)}")


def read_legacy_dump(path: Path) -> dict[str, list[dict[str, Any]]]:
    source = path.read_text(encoding="utf-8")
    tables: dict[str, list[dict[str, Any]]] = {name: [] for name in SOURCE_TABLES}
    declared = _declared_tables(source)
    missing_tables = sorted(SOURCE_TABLES - declared.keys())
    if missing_tables:
        raise MigrationError("Tables source absentes du dump : " + ", ".join(missing_tables))
    for table, expected in SOURCE_REQUIRED_COLUMNS.items():
        missing = expected - set(declared[table])
        if missing:
            raise MigrationError(f"Colonnes source absentes de {table} : {', '.join(sorted(missing))}")
    for table, columns, rows in _dump_inserts(source):
        if table not in SOURCE_TABLES:
            continue
        missing = SOURCE_REQUIRED_COLUMNS[table] - set(columns)
        if missing:
            raise MigrationError(f"Colonnes source manquantes dans un INSERT de {table} : {', '.join(sorted(missing))}")
        tables[table].extend(dict(zip(columns, row)) for row in rows)
    return tables


def _text(value: Any) -> str | None:
    if value is None:
        return None
    result = str(value).strip()
    return result or None


def _category_name(value: Any) -> str | None:
    """Keep the exact legacy category label; only reject labels made of whitespace."""
    if value is None:
        return None
    result = str(value)
    return result if result.strip() else None


def _int(value: Any, context: str, *, default: int | None = None) -> int | None:
    if value is None or str(value).strip() == "":
        return default
    try:
        numeric = Decimal(str(value).strip())
        if numeric != numeric.to_integral_value():
            raise ValueError
        return int(numeric)
    except (TypeError, ValueError):
        raise MigrationError(f"Valeur entière invalide pour {context}.") from None


def _float(value: Any, context: str, *, default: float | None = None) -> float | None:
    if value is None or str(value).strip() == "":
        return default
    try:
        result = float(str(value).strip())
        if not math.isfinite(result):
            raise ValueError
        return result
    except (TypeError, ValueError):
        raise MigrationError(f"Valeur numérique invalide pour {context}.") from None


def _normal(value: str) -> str:
    value = unicodedata.normalize("NFKD", value.strip().casefold())
    value = "".join(char for char in value if not unicodedata.combining(char))
    return re.sub(r"[^a-z0-9]+", "", value)


def _piece_type(value: Any, source_id: Any, overrides: dict[str, str] | None = None) -> str:
    key = _normal(_text(value) or "")
    mapping = LEGACY_PIECE_TYPES.copy()
    for legacy_type, target_type in (overrides or {}).items():
        mapping[_normal(legacy_type)] = target_type
    if key not in mapping:
        raise MigrationError(f"Type de pièce source inconnu pour l'identifiant {source_id}.")
    return mapping[key]


def _id(row: dict[str, Any], name: str, table: str) -> int:
    value = _int(row.get(name), f"{table}.{name}")
    if value is None or value <= 0:
        raise MigrationError(f"Identifiant invalide dans {table}.{name}.")
    return value


def _load_category_overrides(path: Path | None) -> dict[str, dict[str, Any]]:
    if path is None:
        return {"pieces": {}, "main_doeuvre": {}, "piece_types": {}}
    try:
        payload = json.loads(path.read_text(encoding="utf-8"))
        if payload.get("pieces") or payload.get("main_doeuvre"):
            raise MigrationError(
                "Les alias de catégories sont désactivés : seuls les noms strictement identiques partagent un ID. "
                "Les catégories absentes seront créées automatiquement."
            )
        result = {"pieces": {}, "main_doeuvre": {}}
        result["piece_types"] = {
            str(source): str(target).upper()
            for source, target in payload.get("piece_types", {}).items()
        }
        invalid_types = {value for value in result["piece_types"].values()} - {"PDP", "PDG", "PDS"}
        if invalid_types:
            raise MigrationError("Types de pièce cibles invalides dans le JSON; valeurs permises : PDP, PDG, PDS.")
        return result
    except (OSError, ValueError, TypeError) as exc:
        raise MigrationError(f"Fichier de correspondance catégories invalide : {exc}") from None


def _resolve_categories(cursor: Any, source_rows: list[dict[str, Any]], source_column: str,
                        table: str, garage_id: int | None, label: str,
                        *, create_missing: bool = False) -> tuple[dict[str, int], list[str]]:
    if table == "categories":
        cursor.execute("SELECT id, nom, garage_id FROM categories")
    else:
        cursor.execute("SELECT id, nom, NULL::bigint AS garage_id FROM categorie_main_doeuvre")
    candidates: dict[str, list[tuple[int, int | None]]] = {}
    for category_id, name, category_garage in cursor.fetchall():
        candidates.setdefault(str(name), []).append((int(category_id), category_garage))
    resolved: dict[str, int] = {}
    sources = sorted({_category_name(row.get(source_column)) for row in source_rows
                      if _category_name(row.get(source_column)) is not None})
    problems: list[str] = []
    created: list[str] = []
    pdg_depot_id: int | None = None
    for source_name in sources:
        assert source_name is not None
        found = candidates.get(source_name, [])
        if table == "categories":
            found = [(candidate_id, category_garage) for candidate_id, category_garage in found
                     if category_garage in (None, garage_id)]
            garage_matches = [item for item in found if item[1] == garage_id]
            global_matches = [item for item in found if item[1] is None]
            found = garage_matches if garage_matches else global_matches
        if len(found) == 1:
            resolved[source_name] = found[0][0]
            continue
        if len(found) > 1:
            problems.append(f"{label} {source_name!r} : {len(found)} catégories cibles portent exactement ce nom")
            continue
        if not create_missing:
            created.append(source_name)
            continue
        if table == "categories":
            cursor.execute("INSERT INTO categories (nom, garage_id) VALUES (%s, %s) RETURNING id, nom, garage_id",
                           (source_name, garage_id))
            category_id, inserted_name, inserted_garage_id = cursor.fetchone()
            if inserted_name != source_name or int(inserted_garage_id) != int(garage_id):
                raise MigrationError(f"Vérification après création échouée pour la catégorie de pièce {source_name!r}.")
            category_id = int(category_id)
            if pdg_depot_id is None:
                pdg_depot_id = _get_or_create_pdg_depot(cursor, int(garage_id))
            cursor.execute("INSERT INTO depot_categories (categorie_id, depot_id) VALUES (%s, %s)",
                           (category_id, pdg_depot_id))
            cursor.execute("SELECT 1 FROM depot_categories WHERE categorie_id = %s AND depot_id = %s",
                           (category_id, pdg_depot_id))
            if not cursor.fetchone():
                raise MigrationError(f"Vérification après rattachement au dépôt PDG échouée pour {source_name!r}.")
        else:
            cursor.execute("INSERT INTO categorie_main_doeuvre (nom) VALUES (%s) RETURNING id, nom", (source_name,))
            category_id, inserted_name = cursor.fetchone()
            if inserted_name != source_name:
                raise MigrationError(f"Vérification après création échouée pour la catégorie de main-d'œuvre {source_name!r}.")
            category_id = int(category_id)
        candidates.setdefault(source_name, []).append((category_id, garage_id if table == "categories" else None))
        resolved[source_name] = category_id
        created.append(source_name)
    if problems:
        raise MigrationError("Correspondances de catégories à corriger :\n  - " + "\n  - ".join(problems))
    return resolved, created


def _get_or_create_pdg_depot(cursor: Any, garage_id: int) -> int:
    cursor.execute(
        "SELECT id FROM depots WHERE garage_id = %s AND UPPER(nom) = 'PDG' ORDER BY id LIMIT 1",
        (garage_id,),
    )
    depot = cursor.fetchone()
    if depot:
        return int(depot[0])
    cursor.execute("SELECT id FROM depots WHERE garage_id IS NULL AND UPPER(nom) = 'PDG' ORDER BY id LIMIT 1")
    depot = cursor.fetchone()
    if depot:
        return int(depot[0])
    cursor.execute(
        "INSERT INTO depots (nom, description, garage_id) VALUES (%s, %s, %s) RETURNING id",
        ("PDG", "Dépôt automatique pour pièces générées (PDG)", garage_id),
    )
    return int(cursor.fetchone()[0])


def _insert_rows(cursor: Any, table: str, columns: list[str], rows: list[tuple[Any, ...]]) -> None:
    if not rows:
        return
    fields = ", ".join(columns)
    placeholders = ", ".join(["%s"] * len(columns))
    cursor.executemany(f"INSERT INTO {table} ({fields}) VALUES ({placeholders})", rows)


def _target_column_sets(cursor: Any) -> dict[str, set[str]]:
    cursor.execute(
        "SELECT table_name, column_name FROM information_schema.columns "
        "WHERE table_schema = current_schema() AND table_name = ANY(%s)",
        (list(DESTINATION_TABLES),),
    )
    result: dict[str, set[str]] = {table: set() for table in DESTINATION_TABLES}
    for table, column in cursor.fetchall():
        result[table].add(column)
    missing = [table for table, columns in result.items() if not columns]
    if missing:
        raise MigrationError("Tables cibles absentes du schéma actif : " + ", ".join(sorted(missing)))
    required = {
        "pieces_detachees": {"id", "type", "numero_serie", "designation", "categorie_id", "prix_gros", "pourcentage", "prix_unitaire", "qte_reelle", "seuil_minimum", "stock_magasin", "stock_atelier", "statut", "garage_id", "depot_id", "created_at", "updated_at"},
        "fournisseurs": {"id", "numero", "code", "nom", "phone", "email", "adresse", "remise", "archived", "garage_id", "created_at", "updated_at"},
        "main_doeuvre": {"id", "numero_serie", "description", "prix", "categorie_id", "nbre_heure", "is_archived", "created_at", "updated_at"},
        "users": {"id", "matricule", "phone", "username", "first_name", "last_name", "email", "password", "type", "enabled", "created_at", "updated_at"},
        "clients": {"id", "code_client", "adresse", "montant_remise", "type_client"},
        "vehicules": {"id", "immatriculation", "client_id", "numero_chassis", "marque", "modele", "annee", "kilometrage", "actif", "archive_par_client", "created_at", "updated_at"},
    }
    for table, expected in required.items():
        absent = expected - result[table]
        if absent:
            raise MigrationError(f"Colonnes requises absentes dans {table} : {', '.join(sorted(absent))}")
    return result


def _validate_target_schema(cursor: Any) -> None:
    schema_tables = sorted(DESTINATION_TABLES | REFERENCE_TABLES | {"depot_categories"})
    cursor.execute(
        "SELECT table_name, column_name, data_type, is_nullable, column_default, is_identity, is_generated "
        "FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = ANY(%s)",
        (schema_tables,),
    )
    metadata = {(table, column): (data_type, is_nullable == "YES", column_default, is_identity, is_generated)
                for table, column, data_type, is_nullable, column_default, is_identity, is_generated in cursor.fetchall()}
    expected_columns = {
        ("garages", "id"), ("categories", "id"), ("categories", "nom"), ("categories", "garage_id"),
        ("categorie_main_doeuvre", "id"), ("categorie_main_doeuvre", "nom"),
        ("depots", "id"), ("depots", "nom"), ("depots", "garage_id"),
        ("depot_categories", "categorie_id"), ("depot_categories", "depot_id"),
    }
    expected_columns |= {(table, column) for table, columns in {
        "pieces_detachees": {"id", "type", "numero_serie", "designation", "categorie_id", "prix_gros", "pourcentage", "prix_unitaire", "qte_reelle", "seuil_minimum", "stock_magasin", "stock_atelier", "statut", "garage_id", "depot_id", "created_at", "updated_at"},
        "fournisseurs": {"id", "numero", "code", "nom", "phone", "email", "adresse", "remise", "archived", "garage_id", "created_at", "updated_at"},
        "main_doeuvre": {"id", "numero_serie", "description", "prix", "categorie_id", "nbre_heure", "is_archived", "created_at", "updated_at"},
        "users": {"id", "matricule", "phone", "username", "first_name", "last_name", "email", "password", "type", "enabled", "created_at", "updated_at"},
        "clients": {"id", "code_client", "adresse", "montant_remise", "type_client"},
        "vehicules": {"id", "immatriculation", "client_id", "numero_chassis", "marque", "modele", "annee", "kilometrage", "actif", "archive_par_client", "created_at", "updated_at"},
    }.items() for column in columns}
    missing = sorted(expected_columns - metadata.keys())
    if missing:
        formatted = ", ".join(f"{table}.{column}" for table, column in missing)
        raise MigrationError(f"Schéma cible incomplet dans {', '.join(schema_tables)} : {formatted}")

    type_families = {
        "integer": {"smallint", "integer", "bigint"},
        "numeric": {"smallint", "integer", "bigint", "numeric", "decimal", "real", "double precision"},
        "text": {"character varying", "character", "text"},
        "boolean": {"boolean"},
        "timestamp": {"timestamp without time zone", "timestamp with time zone"},
    }
    type_rules: dict[tuple[str, str], str] = {}
    for table in DESTINATION_TABLES | REFERENCE_TABLES:
        type_rules[(table, "id")] = "integer"
    type_rules[("depot_categories", "categorie_id")] = "integer"
    type_rules[("depot_categories", "depot_id")] = "integer"
    for table, columns in {
        "pieces_detachees": {"type": "text", "numero_serie": "text", "designation": "text", "categorie_id": "integer", "prix_gros": "numeric", "pourcentage": "numeric", "prix_unitaire": "numeric", "stock_magasin": "numeric", "stock_atelier": "numeric", "statut": "text", "garage_id": "integer", "depot_id": "integer", "created_at": "timestamp", "updated_at": "timestamp"},
        "fournisseurs": {"numero": "text", "code": "text", "nom": "text", "phone": "text", "email": "text", "adresse": "text", "remise": "numeric", "archived": "boolean", "garage_id": "integer", "created_at": "timestamp", "updated_at": "timestamp"},
        "main_doeuvre": {"numero_serie": "text", "description": "text", "prix": "numeric", "categorie_id": "integer", "nbre_heure": "integer", "is_archived": "boolean", "created_at": "timestamp", "updated_at": "timestamp"},
        "users": {"matricule": "text", "phone": "text", "username": "text", "first_name": "text", "last_name": "text", "email": "text", "password": "text", "type": "text", "enabled": "boolean", "created_at": "timestamp", "updated_at": "timestamp"},
        "clients": {"code_client": "text", "adresse": "text", "montant_remise": "numeric", "type_client": "text"},
        "vehicules": {"immatriculation": "text", "client_id": "integer", "numero_chassis": "text", "marque": "text", "modele": "text", "annee": "integer", "kilometrage": "numeric", "actif": "boolean", "archive_par_client": "boolean", "created_at": "timestamp", "updated_at": "timestamp"},
        "garages": {"id": "integer"}, "categories": {"id": "integer", "nom": "text", "garage_id": "integer"},
        "categorie_main_doeuvre": {"id": "integer", "nom": "text"},
        "depots": {"id": "integer", "nom": "text", "garage_id": "integer"},
    }.items():
        for column, family in columns.items():
            type_rules[(table, column)] = family
    type_rules[("pieces_detachees", "qte_reelle")] = "numeric"
    type_rules[("pieces_detachees", "seuil_minimum")] = "numeric"
    if ("pieces_detachees", "deleted") in metadata:
        type_rules[("pieces_detachees", "deleted")] = "boolean"
    for key, family in type_rules.items():
        actual = metadata[key][0]
        if actual not in type_families[family]:
            raise MigrationError(f"Type PostgreSQL incompatible pour {key[0]}.{key[1]} : {actual} (attendu {family}).")

    not_null = {
        ("categories", "nom"), ("categorie_main_doeuvre", "nom"), ("depots", "nom"),
        ("depot_categories", "categorie_id"), ("depot_categories", "depot_id"),
    } | {("pieces_detachees", c) for c in ("id", "type", "numero_serie", "designation", "pourcentage", "statut", "created_at")}
    not_null |= {("fournisseurs", c) for c in ("id", "numero", "nom", "archived", "created_at")}
    not_null |= {("main_doeuvre", c) for c in ("id", "description", "prix", "nbre_heure", "is_archived", "created_at")}
    not_null |= {("users", c) for c in ("id", "matricule", "phone", "username", "first_name", "last_name", "email", "password", "type", "enabled", "created_at")}
    not_null |= {("clients", c) for c in ("id", "type_client")}
    not_null |= {("vehicules", c) for c in ("id", "immatriculation", "client_id", "marque", "modele", "kilometrage", "actif", "archive_par_client", "created_at")}
    nullable_mismatches = [f"{table}.{column}" for table, column in not_null if metadata[(table, column)][1]]
    if nullable_mismatches:
        raise MigrationError("Colonnes cibles obligatoires déclarées NULL : " + ", ".join(sorted(nullable_mismatches)))

    missing_defaults = [
        f"{table}.{column}"
        for (table, column), (_, nullable, column_default, identity, generated) in metadata.items()
        if table in DESTINATION_TABLES
        and column not in INSERT_COLUMNS[table]
        and not (table == "pieces_detachees" and column == "type_piece")
        and not nullable
        and column_default is None
        and identity != "YES"
        and generated == "NEVER"
    ]
    if missing_defaults:
        raise MigrationError(
            "Colonnes cibles obligatoires sans valeur migrée ni défaut PostgreSQL : "
            + ", ".join(sorted(missing_defaults))
            + ". Ajouter une valeur par défaut explicite au mapping avant le transfert."
        )

    constraint_tables = sorted(DESTINATION_TABLES | {"depot_categories"})
    cursor.execute(
        "SELECT tc.table_name, tc.constraint_type, array_agg(kcu.column_name::text ORDER BY kcu.ordinal_position) "
        "FROM information_schema.table_constraints tc JOIN information_schema.key_column_usage kcu "
        "ON tc.constraint_schema = kcu.constraint_schema AND tc.constraint_name = kcu.constraint_name "
        "AND tc.table_name = kcu.table_name WHERE tc.constraint_schema = current_schema() "
        "AND tc.table_name = ANY(%s) AND tc.constraint_type IN ('PRIMARY KEY', 'UNIQUE') "
        "GROUP BY tc.table_name, tc.constraint_type, tc.constraint_name",
        (constraint_tables,),
    )
    keys: dict[str, set[frozenset[str]]] = {table: set() for table in constraint_tables}
    primary_keys: dict[str, set[tuple[str, ...]]] = {table: set() for table in constraint_tables}
    for table, constraint_type, columns in cursor.fetchall():
        if constraint_type == "PRIMARY KEY":
            primary_keys[table].add(tuple(columns))
        else:
            keys[table].add(frozenset(columns))
    for table in DESTINATION_TABLES:
        if primary_keys[table] != {("id",)}:
            raise MigrationError(f"Clé primaire id absente ou inattendue sur {table}.")
    unique_required = {
        "pieces_detachees": [{"garage_id", "numero_serie"}],
        "fournisseurs": [],
        "main_doeuvre": [],
        "users": [{"matricule"}, {"phone"}, {"username"}, {"email"}],
        "clients": [{"code_client"}],
        "vehicules": [{"immatriculation"}, {"numero_chassis"}],
    }
    for table, required_keys in unique_required.items():
        for key in required_keys:
            if frozenset(key) not in keys[table]:
                raise MigrationError(f"Contrainte UNIQUE absente sur {table}({', '.join(sorted(key))}).")

    cursor.execute(
        "SELECT tc.table_name, kcu.column_name, ccu.table_name, ccu.column_name "
        "FROM information_schema.table_constraints tc JOIN information_schema.key_column_usage kcu "
        "ON tc.constraint_schema = kcu.constraint_schema AND tc.constraint_name = kcu.constraint_name "
        "AND tc.table_name = kcu.table_name JOIN information_schema.constraint_column_usage ccu "
        "ON ccu.constraint_schema = tc.constraint_schema AND ccu.constraint_name = tc.constraint_name "
        "WHERE tc.constraint_schema = current_schema() AND tc.table_name = ANY(%s) "
        "AND tc.constraint_type = 'FOREIGN KEY'",
        (constraint_tables,),
    )
    foreign_keys = set(cursor.fetchall())
    expected_foreign_keys = {
        ("pieces_detachees", "categorie_id", "categories", "id"),
        ("pieces_detachees", "garage_id", "garages", "id"),
        ("pieces_detachees", "depot_id", "depots", "id"),
        ("fournisseurs", "garage_id", "garages", "id"),
        ("main_doeuvre", "categorie_id", "categorie_main_doeuvre", "id"),
        ("clients", "id", "users", "id"),
        ("vehicules", "client_id", "clients", "id"),
        ("depot_categories", "categorie_id", "categories", "id"),
        ("depot_categories", "depot_id", "depots", "id"),
    }
    missing_foreign_keys = expected_foreign_keys - foreign_keys
    if missing_foreign_keys:
        formatted = ", ".join(f"{source}.{column}→{target}.{target_column}"
                               for source, column, target, target_column in sorted(missing_foreign_keys))
        raise MigrationError("Clés étrangères cibles absentes : " + formatted)


def _check_unused_ids(cursor: Any, rows_by_target: dict[str, list[dict[str, Any]]]) -> None:
    for table, rows in rows_by_target.items():
        ids = sorted({int(row["id"]) for row in rows})
        if not ids:
            continue
        cursor.execute(f"SELECT id FROM {table} WHERE id = ANY(%s) LIMIT 1", (ids,))
        if cursor.fetchone():
            raise MigrationError(f"Au moins un ID source existe déjà dans {table}; aucune donnée ne sera écrasée.")
    client_ids = sorted({int(row["id"]) for row in rows_by_target["users"]})
    cursor.execute("SELECT id FROM clients WHERE id = ANY(%s) LIMIT 1", (client_ids,))
    if cursor.fetchone():
        raise MigrationError("Au moins un ID client existe déjà dans clients; aucune donnée ne sera écrasée.")


def _check_existing_unique_conflicts(cursor: Any, garage_id: int, pieces: list[tuple[Any, ...]],
                                    users: list[tuple[Any, ...]], clients: list[tuple[Any, ...]],
                                    vehicles: list[tuple[Any, ...]]) -> None:
    checks = [
        ("pieces_detachees", "numero_serie", [row[2] for row in pieces], "garage_id = %s", (garage_id,), "référence de pièce"),
        ("users", "matricule", [row[1] for row in users], "", (), "matricule client"),
        ("users", "phone", [row[2] for row in users], "", (), "téléphone client"),
        ("users", "username", [row[3] for row in users], "", (), "identifiant client"),
        ("users", "email", [row[6] for row in users], "", (), "e-mail client"),
        ("clients", "code_client", [row[1] for row in clients if row[1] is not None], "", (), "code client"),
        ("vehicules", "immatriculation", [row[1] for row in vehicles], "", (), "immatriculation"),
        ("vehicules", "numero_chassis", [row[3] for row in vehicles if row[3] is not None], "", (), "numéro de châssis"),
    ]
    for table, column, values, clause, params, label in checks:
        if not values:
            continue
        where = f"{clause} AND " if clause else ""
        cursor.execute(
            f"SELECT 1 FROM {table} WHERE {where}{column} = ANY(%s) LIMIT 1",
            (*params, values),
        )
        if cursor.fetchone():
            raise MigrationError(f"Au moins un(e) {label} source existe déjà dans {table}; valeur non modifiée.")


def _same_value(expected: Any, actual: Any) -> bool:
    if expected is None or actual is None:
        return expected is actual
    if isinstance(expected, (int, float, Decimal)) and not isinstance(expected, bool):
        if isinstance(actual, (int, float, Decimal)) and not isinstance(actual, bool):
            try:
                return Decimal(str(expected)) == Decimal(str(actual))
            except InvalidOperation:
                return False
    return expected == actual


def _insert_and_verify(cursor: Any, table: str, columns: list[str], rows: list[tuple[Any, ...]]) -> None:
    if not rows:
        return
    _insert_rows(cursor, table, columns, rows)
    ids = [row[columns.index("id")] for row in rows]
    cursor.execute(f"SELECT {', '.join(columns)} FROM {table} WHERE id = ANY(%s)", (ids,))
    actual_rows = {int(row[0]): row for row in cursor.fetchall()}
    if set(actual_rows) != set(ids):
        raise MigrationError(f"Vérification après insertion échouée pour {table}: nombre/IDs différents.")
    expected_rows = {int(row[columns.index("id")]): row for row in rows}
    for ident, expected in expected_rows.items():
        actual = actual_rows[ident]
        mismatched = [column for column, expected_value, actual_value in zip(columns, expected, actual)
                      if not _same_value(expected_value, actual_value)]
        if mismatched:
            raise MigrationError(f"Vérification après insertion échouée pour {table} id={ident}; colonnes : {', '.join(mismatched)}.")


def _rows_for_target_schema(table: str, rows: list[tuple[Any, ...]], target_columns: dict[str, set[str]]) -> tuple[list[str], list[tuple[Any, ...]]]:
    columns = [column for column in INSERT_COLUMNS[table] if column in target_columns[table]]
    source_indexes = PIECE_ROW_INDEX if table == "pieces_detachees" else {
        column: index for index, column in enumerate(INSERT_COLUMNS[table])
    }
    if table == "pieces_detachees" and "type_piece" in target_columns[table]:
        # Older OAS deployments keep the former discriminator alongside type.
        columns.append("type_piece")
        source_indexes = {**source_indexes, "type_piece": source_indexes["type"]}
    mapped_rows = [tuple(row[source_indexes[column]] for column in columns) for row in rows]
    return columns, mapped_rows


def _validate_sequences(cursor: Any) -> None:
    for table in ("pieces_detachees", "fournisseurs", "main_doeuvre", "users", "vehicules",
                  "categories", "categorie_main_doeuvre", "depots"):
        cursor.execute("SELECT pg_get_serial_sequence(%s, 'id')", (table,))
        if not cursor.fetchone()[0]:
            raise MigrationError(f"Séquence/identity absente sur {table}.id; l'import ne peut pas synchroniser les IDs.")


def _synchronize_sequences(cursor: Any) -> None:
    for table in ("pieces_detachees", "fournisseurs", "main_doeuvre", "users", "vehicules"):
        cursor.execute("SELECT pg_get_serial_sequence(%s, 'id')", (table,))
        sequence = cursor.fetchone()[0]
        cursor.execute(f"SELECT COALESCE(MAX(id), 0) FROM {table}")
        max_id = int(cursor.fetchone()[0])
        cursor.execute("SELECT pg_sequence_last_value(%s::regclass)", (sequence,))
        last_value = cursor.fetchone()[0]
        if max_id > 0 and (last_value is None or int(last_value) < max_id):
            cursor.execute("SELECT setval(%s::regclass, %s, true)", (sequence, max_id))


def _map_rows(tables: dict[str, list[dict[str, Any]]], piece_categories: dict[str, int],
              labor_categories: dict[str, int], garage_id: int, password_hash: str,
              cursor: Any, piece_type_overrides: dict[str, str]) -> tuple[list[tuple[Any, ...]], ...]:
    now = datetime.now(timezone.utc).replace(tzinfo=None)
    pieces: list[tuple[Any, ...]] = []
    for row in tables["articleauto"]:
        ident = _id(row, "numAa", "articleauto")
        category_name = _category_name(row.get("catAa"))
        if not category_name:
            raise MigrationError(f"Catégorie vide pour la pièce d'identifiant {ident}.")
        pieces.append((ident, _piece_type(row.get("typeAa"), ident, piece_type_overrides), _text(row.get("numSerieAa")),
            _text(row.get("refAa")), piece_categories[category_name],
            _float(row.get("prixGrosAa"), f"articleauto#{ident}.prixGrosAa"),
            _float(row.get("pourcentageAa"), f"articleauto#{ident}.pourcentageAa", default=0),
            _float(row.get("prixVenteAa"), f"articleauto#{ident}.prixVenteAa"),
            _float(row.get("qteAa"), f"articleauto#{ident}.qteAa"),
            _float(row.get("stockMag"), f"articleauto#{ident}.stockMag"),
            _float(row.get("stockAtelier"), f"articleauto#{ident}.stockAtelier"),
            DEFAULT_PIECE_STATUS, DEFAULT_PIECE_MINIMUM_STOCK, garage_id,
            DEFAULT_PIECE_DEPOT_ID, now, now, DEFAULT_PIECE_DELETED))

    suppliers: list[tuple[Any, ...]] = []
    for row in tables["fournisseur"]:
        ident = _id(row, "numFr", "fournisseur")
        code = _text(row.get("codeFr"))
        suppliers.append((ident, code or f"LEGACY-FO-{ident}", code,
            _text(row.get("nomFr")), _text(row.get("telFr")), _text(row.get("emailFr")),
            _text(row.get("adresseFr")), _int(row.get("remiseFr"), f"fournisseur#{ident}.remiseFr"), DEFAULT_SUPPLIER_ARCHIVED,
            garage_id, now, now))

    labor: list[tuple[Any, ...]] = []
    for row in tables["maindeuvre"]:
        ident = _id(row, "numMe", "maindeuvre")
        category_name = _category_name(row.get("catMe"))
        if not category_name:
            raise MigrationError(f"Catégorie vide pour la main-d'œuvre d'identifiant {ident}.")
        labor.append((ident, _text(row.get("numSerieMe")),
            _text(row.get("designationMe")),
            _float(row.get("prixMe"), f"maindeuvre#{ident}.prixMe"), labor_categories[category_name],
            _int(row.get("heureMe"), f"maindeuvre#{ident}.heureMe"), DEFAULT_LABOR_ARCHIVED, now, now))

    # Contact replacements are prepared separately before mapping the rows.
    users: list[tuple[Any, ...]] = []
    clients: list[tuple[Any, ...]] = []
    for row in tables["client"]:
        ident = _id(row, "numCl", "client")
        email = _text(row.get("emailCl"))
        phone = _text(row.get("telCl"))
        name = _text(row.get("nomCl")) or ""
        code = _text(row.get("codeCl"))
        if code == "-":
            code = None
        users.append((ident, f"LEGACY-CL-{ident}", phone, f"legacy-client-{ident}", name, DEFAULT_CLIENT_LAST_NAME, email,
            password_hash, DEFAULT_CLIENT_TYPE, DEFAULT_CLIENT_ENABLED, now, now))
        clients.append((ident, code, _text(row.get("adresseCl")),
            _int(row.get("remiseCl"), f"client#{ident}.remiseCl"), DEFAULT_CLIENT_BUSINESS_TYPE))

    client_ids = {_id(row, "numCl", "client") for row in tables["client"]}
    vehicles: list[tuple[Any, ...]] = []
    for row in tables["automobile"]:
        ident = _id(row, "numAm", "automobile")
        client_id = _id(row, "numCl", f"automobile#{ident}")
        if client_id not in client_ids:
            raise MigrationError(f"Le véhicule {ident} référence un client {client_id} absent du dump client.")
        vehicles.append((ident, _text(row.get("numImAm")), client_id,
            _text(row.get("chassisAm")), _text(row.get("marqueAm")),
            _text(row.get("modeleAm")), _int(row.get("anneeAm"), f"automobile#{ident}.anneeAm"),
            _float(row.get("kmAm"), f"automobile#{ident}.kmAm"),
            DEFAULT_VEHICLE_ACTIVE, DEFAULT_VEHICLE_ARCHIVED_BY_CLIENT, now, now))
    return pieces, suppliers, labor, users, clients, vehicles


def _duplicates(rows: list[dict[str, Any]], column: str) -> int:
    values = Counter(str(value).strip().casefold() for row in rows
                     if (value := _text(row.get(column))))
    return sum(count - 1 for count in values.values() if count > 1)


def _client_duplicate_report(rows: list[dict[str, Any]], source_name: str) -> dict[str, Any]:
    """Describe source client collisions without deciding that records are the same person."""
    fields = (
        ("numCl", "identifiant_source_duplique", False),
        ("codeCl", "code_client_duplique", True),
        ("telCl", "telephone_partage", False),
        ("emailCl", "email_partage", False),
    )
    groups: list[dict[str, Any]] = []
    involved_ids: set[str] = set()
    group_counts: dict[str, int] = {}
    repeated_occurrences: dict[str, int] = {}

    for column, kind, ignore_dash in fields:
        values: dict[str, list[tuple[int, dict[str, Any]]]] = {}
        for row_index, row in enumerate(rows, start=1):
            raw_value = _text(row.get(column))
            if raw_value is None or (ignore_dash and raw_value == "-"):
                continue
            normalized = raw_value.casefold()
            values.setdefault(normalized, []).append((row_index, row))

        duplicate_values = [(value, entries) for value, entries in values.items() if len(entries) > 1]
        group_counts[kind] = len(duplicate_values)
        repeated_occurrences[kind] = sum(len(entries) - 1 for _, entries in duplicate_values)

        for normalized, entries in sorted(duplicate_values, key=lambda item: item[0]):
            clients = []
            for row_index, row in entries:
                source_id = _text(row.get("numCl"))
                if source_id is not None:
                    involved_ids.add(source_id)
                clients.append({
                    "ligne_source": row_index,
                    "id_source": source_id,
                    "nom": _text(row.get("nomCl")),
                    "code_client": _text(row.get("codeCl")),
                    "telephone": _text(row.get("telCl")),
                    "email": _text(row.get("emailCl")),
                })
            groups.append({
                "type": kind,
                "champ_source": column,
                "valeur_normalisee": normalized,
                "ids_source": sorted(
                    (_text(row.get("numCl")) for _, row in entries),
                    key=lambda value: (value is None, value or ""),
                ),
                "clients": clients,
            })

    return {
        "titre": "Rapport final des clients candidats au doublon",
        "genere_le_utc": datetime.now(timezone.utc).isoformat(),
        "source": {"fichier": source_name, "table": "client", "lignes": len(rows)},
        "methode": {
            "normalisation": "suppression des espaces en début/fin et comparaison sans distinction majuscules/minuscules",
            "champs_examines": [column for column, _, _ in fields],
            "code_client_vide": "la valeur '-' est ignorée, conformément au mapping de migration",
            "interpretation": "une valeur répétée crée un groupe candidat ; elle ne prouve pas à elle seule que les clients sont la même personne",
            "action_automatique": "aucune fusion, suppression ou modification de client",
        },
        "synthese": {
            "clients_source": len(rows),
            "clients_candidats_distincts": len(involved_ids),
            "groupes_par_type": group_counts,
            "occurrences_en_trop_par_type": repeated_occurrences,
            "groupes_total": len(groups),
        },
        "groupes": groups,
        "limites": [
            "Les coordonnées partagées peuvent appartenir à plusieurs membres d'une famille ou d'une entreprise.",
            "Les noms et véhicules ne sont pas utilisés pour fusionner ou confirmer une identité.",
            "Le rapport décrit les collisions présentes dans la table client du dump ; il ne compare pas ces clients aux comptes déjà présents dans OAS.",
        ],
    }


def _replace_duplicate_client_contacts(cursor: Any, rows: list[dict[str, Any]]) -> list[dict[str, Any]]:
    """Reserve every original value before allocating replacements."""
    cursor.execute("SELECT email, phone FROM users")
    existing = cursor.fetchall()
    result = sorted((row.copy() for row in rows), key=lambda row: _id(row, "numCl", "client"))
    for index, column in enumerate(("emailCl", "telCl")):
        reserved = {value.casefold() for row in rows if (value := _text(row[column]))}
        reserved.update(value.casefold() for row in existing if (value := _text(row[index])))
        seen = set()
        for row in result:
            value = _text(row[column])
            if value is None:
                continue
            key = value.casefold()
            if key not in seen:
                seen.add(key)
                continue
            while True:
                token = secrets.token_hex(8)
                candidate = f"{token}@oas.invalid" if index == 0 else f"OAS-{token}"
                if candidate not in reserved:
                    reserved.add(candidate)
                    row[column] = candidate
                    break
    return result


def _prepare_vehicles(tables: dict[str, list[dict[str, Any]]]) -> tuple[list[dict[str, Any]], list[dict[str, Any]]]:
    rows = sorted(tables["automobile"], key=lambda row: _id(row, "numAm", "automobile"))
    owners = {_id(row, "numCl", "client") for row in tables["client"]}
    identifiers = ("numImAm", "chassisAm")
    reserved = {col: {str(row[col]).strip().casefold() for row in rows} for col in identifiers}
    seen = {col: set() for col in identifiers}
    eligible, report = [], []
    for original in rows:
        row = original.copy()
        source_id = _id(row, "numAm", "automobile")
        repeated = []
        for col in identifiers:
            value = (_text(row[col]) or "").casefold()
            if value and value in seen[col]:
                repeated.append(col)
            if value:
                seen[col].add(value)
        reasons = []
        if len(repeated) == 2:
            reasons.append("immatriculation et châssis surnuméraires")
        if _int(row["numCl"], "automobile.numCl") not in owners:
            reasons.append("propriétaire absent")
        if reasons:
            report.append({"id_source": source_id, "statut": "écarté", "motifs": reasons})
            continue

        defaults = {}
        for col in identifiers:
            if col not in repeated and (col != "numImAm" or _text(row[col])):
                continue
            candidate = f"OAS-{source_id}"
            while candidate.casefold() in reserved[col]:
                candidate += "X"
            reserved[col].add(candidate.casefold())
            defaults[col] = candidate
        for col, placeholder in (("marqueAm", "Non renseignée"), ("modeleAm", "Non renseigné")):
            if _text(row[col]) in (None, "-"):
                defaults[col] = placeholder
        for col, convert, fallback in (("kmAm", _float, 0), ("anneeAm", _int, None)):
            try:
                number = convert(row[col], f"automobile.{col}")
            except MigrationError:
                number = None
            if number is None or number < 0 or (col == "anneeAm" and number == 0):
                defaults[col] = fallback
        row.update(defaults)
        eligible.append(row)
        if defaults:
            report.append({"id_source": source_id, "statut": "corrigé", "valeurs_appliquées": defaults})
    return eligible, report


def _source_blockers(tables: dict[str, list[dict[str, Any]]], piece_type_overrides: dict[str, str]) -> list[str]:
    client_ids = {_id(row, "numCl", "client") for row in tables["client"]}
    orphan_vehicles = sum(1 for row in tables["automobile"]
                          if _int(row.get("numCl"), "automobile.numCl") not in client_ids)
    invalid_km = 0
    for row in tables["automobile"]:
        try:
            _float(row.get("kmAm"), "automobile.kmAm", default=0)
        except MigrationError:
            invalid_km += 1
    known_types = LEGACY_PIECE_TYPES.keys() | {_normal(key) for key in piece_type_overrides}
    uncovered_types = sum(1 for row in tables["articleauto"]
                          if _normal(_text(row.get("typeAa")) or "") not in known_types)
    blockers = []
    for table, column, label in [
        ("articleauto", "numAa", "IDs source pièce dupliqués"),
        ("fournisseur", "numFr", "IDs source fournisseur dupliqués"),
        ("maindeuvre", "numMe", "IDs source main-d'œuvre dupliqués"),
        ("client", "numCl", "IDs source client dupliqués"),
        ("automobile", "numAm", "IDs source véhicule dupliqués"),
    ]:
        count = _duplicates(tables[table], column)
        if count:
            blockers.append(f"{count} {label}")
    if uncovered_types:
        blockers.append(f"{uncovered_types} pièce(s) ont un type non mappé (ajouter piece_types au JSON)")
    for table, column, label in [
        ("articleauto", "numSerieAa", "références de pièces dupliquées"),
        ("automobile", "numImAm", "immatriculations dupliquées"),
        ("automobile", "chassisAm", "numéros de châssis dupliqués"),
    ]:
        count = _duplicates(tables[table], column)
        if count:
            blockers.append(f"{count} {label}")
    codes = [row for row in tables["client"] if _text(row.get("codeCl")) not in (None, "-")]
    duplicate_codes = _duplicates(codes, "codeCl")
    if duplicate_codes:
        blockers.append(f"{duplicate_codes} codes client dupliqués (cette colonne est unique dans clients)")
    for table, column, label in [
        ("client", "emailCl", "client(s) sans e-mail requis"),
        ("client", "telCl", "client(s) sans téléphone requis"),
        ("fournisseur", "nomFr", "fournisseur(s) sans nom requis"),
        ("articleauto", "catAa", "pièce(s) sans catégorie requise"),
        ("maindeuvre", "catMe", "main(s)-d'œuvre sans catégorie requise"),
        ("maindeuvre", "designationMe", "main(s)-d'œuvre sans description requise"),
        ("maindeuvre", "heureMe", "main(s)-d'œuvre sans durée requise"),
        ("maindeuvre", "prixMe", "main(s)-d'œuvre sans prix requis"),
        ("automobile", "marqueAm", "véhicule(s) sans marque requise"),
        ("automobile", "modeleAm", "véhicule(s) sans modèle requis"),
        ("automobile", "numImAm", "véhicule(s) sans immatriculation requise"),
        ("automobile", "kmAm", "véhicule(s) sans kilométrage requis"),
        ("articleauto", "numSerieAa", "pièce(s) sans référence requise"),
        ("articleauto", "refAa", "pièce(s) sans désignation requise"),
    ]:
        count = sum(1 for row in tables[table] if _text(row.get(column)) is None)
        if count:
            blockers.append(f"{count} {label}")
    if orphan_vehicles:
        blockers.append(f"{orphan_vehicles} véhicule(s) référencent un client absent du dump")
    if invalid_km:
        blockers.append(f"{invalid_km} kilométrage(s) ne sont pas numériques")
    return blockers


# The first independent lots use database-generated IDs. Later document lots
# must resolve their references through this ledger, never through raw IDs.
REFERENCE_STAGES = {
    "fournisseurs": ("fournisseur", "numFr", "fournisseurs", 1),
    "main-doeuvre": ("maindeuvre", "numMe", "main_doeuvre", 2),
    "pieces": ("articleauto", "numAa", "pieces_detachees", 0),
    "clients": ("client", "numCl", "users", 3),
    "vehicules": ("automobile", "numAm", "vehicules", 5),
}


def _partition_pieces(rows: list[dict]) -> tuple[list[dict], list[dict]]:
    groups: dict[str, list[dict]] = {}
    for row in rows:
        reference = (_text(row["numSerieAa"]) or "").casefold()
        groups.setdefault(reference, []).append(row)
    accepted, rejected = [], []
    business_fields = ("typeAa", "refAa", "catAa", "prixGrosAa", "pourcentageAa", "prixVenteAa")
    for reference, group in groups.items():
        if reference and len(group) == 1:
            accepted.extend(group)
            continue
        differences = [
            field for field in business_fields
            if len({row[field] for row in group}) > 1
        ]
        rejected.append({
            "ids_source": sorted(_id(row, "numAa", "articleauto") for row in group),
            "motif": "référence commune" if reference else "référence manquante",
            "champs_différents": differences,
        })
    return accepted, rejected


def _stage_registry(cursor: Any, garage: int, source: str) -> dict:
    cursor.execute("SELECT to_regclass('oas_legacy_reference_map')")
    if cursor.fetchone()[0] is None:
        return {}
    cursor.execute(
        "SELECT source_id, target_id, source_hash FROM oas_legacy_reference_map "
        "WHERE garage_id = %s AND source_table = %s", (garage, source))
    return {source_id: (target_id, digest) for source_id, target_id, digest in cursor.fetchall()}


def _contact_digest(phone: str, email: str, password_hash: str) -> str:
    return hashlib.sha256(json.dumps((phone, email, password_hash)).encode()).hexdigest()


def _reference_stage(cursor: Any, tables: dict, garage: int, stage: str, apply: bool) -> None:
    source, key, target, index = REFERENCE_STAGES[stage]
    rows = tables[source]
    if not rows:
        raise MigrationError(f"Le lot source {source} est vide.")
    ids = [_id(row, key, source) for row in rows]
    if len(ids) != len(set(ids)):
        raise MigrationError(f"Identifiants dupliqués dans {source}.")
    if source == "fournisseur" and any(not _text(row["nomFr"]) for row in rows):
        raise MigrationError("Nom fournisseur manquant.")
    if source == "maindeuvre" and any(
        not _text(row[col]) for row in rows for col in ("catMe", "designationMe", "prixMe", "heureMe")
    ):
        raise MigrationError("Catégorie, description, tarif ou durée manquants.")
    piece_categories = {}
    categories = {}
    missing = []
    if source == "articleauto":
        rows, rejected = _partition_pieces(rows)
        print(json.dumps({"lot": stage, "rejets": rejected}, ensure_ascii=False))
        if not rows:
            raise MigrationError("Aucune pièce conforme dans ce lot.")
        ids = [_id(row, key, source) for row in rows]
        piece_categories, missing = _resolve_categories(
            cursor, rows, "catAa", "categories", garage, "Pièces", create_missing=apply)
        if not apply:
            piece_categories.update(dict.fromkeys(missing, 0))
    if source == "maindeuvre":
        categories, missing = _resolve_categories(cursor, rows, "catMe", "categorie_main_doeuvre",
                                                  None, "Main-d’œuvre", create_missing=apply)
        if not apply:
            categories.update(dict.fromkeys(missing, 0))
    if source == "automobile":
        rows, report = _prepare_vehicles(tables)
        print(json.dumps({"lot": stage, "décisions": report}, ensure_ascii=False))
        ids = [_id(row, key, source) for row in rows]
    signature = hashlib.sha256(json.dumps(sorted(rows, key=lambda row: _id(row, key, source)),
                                          sort_keys=True).encode()).hexdigest()
    previous = _stage_registry(cursor, garage, source)
    if previous and (set(previous) != set(ids) or any(
        digest.split(":")[0] != signature for _, digest in previous.values()
    )):
        raise MigrationError(f"Le lot source {source} diffère du lot enregistré.")
    subset = {name: rows if name == source else [] for name in SOURCE_TABLES}
    password_hash = ""
    if source == "client" and not previous:
        issues = _source_blockers(subset, {})
        if issues:
            raise MigrationError("Contrôle des clients : " + ", ".join(issues))
        subset[source] = _replace_duplicate_client_contacts(cursor, rows)
        if apply:
            import bcrypt
            password_hash = bcrypt.hashpw(secrets.token_bytes(32), bcrypt.gensalt()).decode("ascii")
    if source == "automobile":
        subset["client"] = tables["client"]
    if source == "articleauto":
        subset[source] = [dict(row, qteAa=0, stockMag=0, stockAtelier=0) for row in rows]
    mapped = _map_rows(subset, piece_categories, categories, garage, password_hash, cursor, {})
    expected = mapped[index]
    client_details = {row[0]: row[1:] for row in mapped[4]} if source == "client" else {}
    if source == "automobile":
        owners = _stage_registry(cursor, garage, "client")
        if any(row[2] not in owners for row in expected):
            raise MigrationError("Le registre ne contient pas tous les propriétaires attendus.")
        expected = [(row[0], row[1], owners[row[2]][0], *row[3:]) for row in expected]
    fields = list(INSERT_COLUMNS[target])
    if source == "articleauto":
        fields, expected = _rows_for_target_schema(target, expected, _target_column_sets(cursor))
    columns = [column for column in fields if column not in ("id", "created_at", "updated_at")]
    indexes = [fields.index(column) for column in columns]
    for row in expected:
        source_id = row[0]
        if previous:
            target_id = previous[source_id][0]
        elif apply:
            insert_fields = fields[1:]
            placeholders = ", ".join(["%s"] * len(insert_fields))
            cursor.execute(f"INSERT INTO {target} ({', '.join(insert_fields)}) VALUES ({placeholders}) RETURNING id", row[1:])
            target_id = cursor.fetchone()[0]
            digest = signature
            if source == "client":
                cursor.execute(
                    "INSERT INTO clients (id, code_client, adresse, montant_remise, type_client) "
                    "VALUES (%s, %s, %s, %s, %s)", (target_id, *client_details[source_id]))
                digest += ":" + _contact_digest(row[2], row[6], row[7])
            cursor.execute(
                "INSERT INTO oas_legacy_reference_map VALUES (%s, %s, %s, %s, %s)",
                (garage, source, source_id, target_id, digest))
        else:
            continue
        cursor.execute(f"SELECT {', '.join(columns)} FROM {target} WHERE id = %s", (target_id,))
        actual = cursor.fetchone()
        if source == "client" and actual is not None:
            observed = dict(zip(columns, actual, strict=True))
            digest = _contact_digest(observed["phone"], observed["email"], observed["password"])
            if previous and previous[source_id][1] != signature + ":" + digest:
                raise MigrationError(f"Coordonnées ou état du compte modifiés pour le client source {source_id}.")
            cursor.execute("SELECT code_client, adresse, montant_remise, type_client FROM clients WHERE id = %s",
                           (target_id,))
            details = cursor.fetchone()
            if details is None or not all(_same_value(want, got) for want, got in
                                          zip(client_details[source_id], details, strict=True)):
                raise MigrationError(f"Fiche client OAS non conforme pour l’ID source {source_id}.")
            if previous:
                row = tuple(observed[col] if col in ("email", "phone", "password") else row[i]
                            for i, col in enumerate(fields))
        if actual is None or not all(_same_value(want, got) for want, got in zip((row[i] for i in indexes), actual, strict=True)):
            raise MigrationError(f"Données ou relation différentes pour {source}, ID source {source_id}.")
    print(f"{stage} · {len(rows)} lignes · {len(missing)} catégories à créer"
          + (" · valeurs et relations relues" if previous or apply else " · mapping préparé"))


DOCUMENT_STAGES = {"agents": "agent", "devis-previsionnels": "devis_previsionnel",
                   "bons-commande": "bc", "bons-livraison": "bl", "proformas": "proformat",
                   "factures": "facture", "notes-prix": "notedeprix",
                   "avoirs-ttc": "avoirf", "avoirs-ht": "avoirnp", "bons-sortie": "bs", "tva-achats": "fact_acheter", "tva-avoirs-achats": "tva_avoir_achete"}
FINANCIAL_STAGES = {
    "bons-livraison": ("bons_de_livraison", "Bl", "ass_aabl", "ass_mebl", "dateModifBl"),
    "proformas": ("proformas", "Pf", "ass_aapf", "ass_mepf", None),
    "factures": ("factures", "Fact", "ass_aafact", "ass_mefact", "dateModif"),
    "notes-prix": ("notes_de_prix", "Np", "ass_aanp", "ass_menp", "dateModifNp"),
    "avoirs-ttc": ("avoirs_ttc", "Af", "ass_aaaf", "ass_meaf", "dateModifAf"),
    "avoirs-ht": ("avoirs_ht", "Anp", "ass_aaanp", "ass_meanp", "dateModifAnp"),
}
PURCHASE_SOURCES = ("ass_aabc", "articleauto_bc", "automobile_bc", "ass_aabs", "ass_mebs")
AGENT_ROLES = {
    "agent": "AGENT", "agent-magasin": "AGENT_MAGASIN",
    "chef-atelier": "CHEF_ATELIER", "super-agent": "SUPER_AGENT",
}


def _read_document_sources(path: Path) -> dict:
    line_tables = [name for spec in FINANCIAL_STAGES.values() for name in spec[2:4]]
    result = {name: [] for name in (*DOCUMENT_STAGES.values(), *PURCHASE_SOURCES, *line_tables)}
    for name, columns, rows in _dump_inserts(path.read_text(encoding="utf-8")):
        if name in result:
            result[name].extend(dict(zip(columns, row, strict=True)) for row in rows)
    return result


def _document_stage(cursor: Any, garage: int, stage: str, rows: list[dict], apply: bool) -> None:
    source = DOCUMENT_STAGES[stage]
    previous = _stage_registry(cursor, garage, source)
    signature = hashlib.sha256(json.dumps(rows, sort_keys=True).encode()).hexdigest()
    if not rows:
        raise MigrationError(f"Lot source vide : {source}.")
    expected = {}
    rejected = []
    if stage == "agents":
        target = "agents"
        columns = ("role", "garage_id")
        for row in rows:
            ident = _id(row, "numAg", source)
            role = AGENT_ROLES.get(_text(row["fonctionAg"]))
            if role and _text(row["nomAg"]):
                expected[ident] = (role, garage)
            else:
                rejected.append({"id_source": ident, "motif": "nom ou rôle manquant"})
    else:
        target = "devis_previsionnels"
        columns = ("date_creation", "kilometrage_vehicule", "montant_total", "notes_reparation",
                   "statut", "agent_id", "client_id", "garage_id", "vehicule_id")
        agents, clients, vehicles = (_stage_registry(cursor, garage, name)
                                     for name in ("agent", "client", "automobile"))
        for row in rows:
            ident = _id(row, "numDp", source)
            try:
                agent = agents[_id(row, "numAg", source)][0]
                client = clients[_id(row, "numCl", source)][0]
                vehicle = vehicles[_id(row, "numAm", source)][0]
                cursor.execute("SELECT client_id FROM vehicules WHERE id = %s", (vehicle,))
                if cursor.fetchone() != (client,):
                    raise ValueError
                date = datetime.fromisoformat(str(row["dateDp"]))
                km = _float(row["kmAmDp"], "devis_previsionnel.kmAmDp")
                amount = _float(row["totalDp"], "devis_previsionnel.totalDp")
                if km is None or amount is None or km < 0:
                    raise ValueError
            except (KeyError, ValueError, MigrationError):
                rejected.append({"id_source": ident, "motif": "relation, date ou montant non conforme"})
                continue
            expected[ident] = (date, km, amount, _text(row["notesRepaDp"]), 0,  # EN_ATTENTE is the first enum ordinal.
                               agent, client, garage, vehicle)
    if previous and set(previous) != set(expected):
        raise MigrationError(f"Périmètre modifié pour {source}.")
    for ident, values in expected.items():
        if ident in previous:
            target_id, digest = previous[ident]
            if digest.split(":")[0] != signature:
                raise MigrationError(f"Source modifiée pour {source}.")
        elif apply:
            if stage == "agents":
                import bcrypt
                record = next(row for row in rows if _id(row, "numAg", source) == ident)
                token = secrets.token_hex(8)
                password = bcrypt.hashpw(secrets.token_bytes(32), bcrypt.gensalt()).decode("ascii")
                cursor.execute(
                    "INSERT INTO users (matricule, phone, username, first_name, last_name, email, "
                    "password, type, enabled, created_at) VALUES "
                    "(%s,%s,%s,%s,%s,%s,%s,'AGENT',false,now()) RETURNING id",
                    (f"LEGACY-AG-{ident}", f"OAS-{token}", f"legacy-agent-{ident}",
                     _text(record["prenomAg"]) or "", _text(record["nomAg"]),
                     f"{token}@oas.invalid", password))
                target_id = cursor.fetchone()[0]
                cursor.execute("INSERT INTO agents (id,role,garage_id) VALUES (%s,%s,%s)",
                               (target_id, *values))
            else:
                placeholders = ", ".join(["%s"] * len(columns))
                cursor.execute(f"INSERT INTO {target} ({', '.join(columns)}) VALUES ({placeholders}) RETURNING id",
                               values)
                target_id = cursor.fetchone()[0]
            cursor.execute("INSERT INTO oas_legacy_reference_map VALUES (%s,%s,%s,%s,%s)",
                           (garage, source, ident, target_id, signature))
        else:
            continue
        cursor.execute(f"SELECT {', '.join(columns)} FROM {target} WHERE id = %s", (target_id,))
        actual = cursor.fetchone()
        if actual is None or not all(_same_value(a, b) for a, b in zip(values, actual, strict=True)):
            raise MigrationError(f"Relecture non conforme dans {source}, ID source {ident}.")
        if stage == "agents":
            cursor.execute("SELECT type, enabled FROM users WHERE id = %s", (target_id,))
            if cursor.fetchone() != ("AGENT", False):
                raise MigrationError(f"État du compte agent non conforme, ID source {ident}.")
    print(json.dumps({"lot": stage, "lignes_conformes": len(expected), "rejets": rejected},
                     ensure_ascii=False))


def _purchase_stage(cursor: Any, garage: int, tables: dict, extra: dict, apply: bool) -> None:
    cursor.execute(
        "SELECT confrelid = 'fournisseurs'::regclass FROM pg_constraint "
        "WHERE conrelid = 'bons_de_commande'::regclass AND contype = 'f' "
        "AND conkey = ARRAY[(SELECT attnum FROM pg_attribute "
        "WHERE attrelid = 'bons_de_commande'::regclass AND attname = 'fournisseur_id')]"
    )
    if cursor.fetchall() != [(True,)]:
        raise MigrationError("La clé étrangère des commandes doit référencer fournisseurs.")
    registry = {name: _stage_registry(cursor, garage, name)
                for name in ("agent", "fournisseur", "automobile", "bc")}
    previous = registry["bc"]
    parts = {row["numAaB"]: row for row in extra["articleauto_bc"]}
    purchase_vehicles = {row["numAmB"]: row for row in extra["automobile_bc"]}
    vehicle_index = {}
    for row in tables["automobile"]:
        key = _purchase_vehicle_key(row, "")
        vehicle_index.setdefault(key, []).append(row["numAm"])
    lines_by_order = {}
    for row in extra["ass_aabc"]:
        lines_by_order.setdefault(row["numBc"], []).append(row)

    headers = ("date_commande", "date_modification", "montantht", "montantttc", "montanttva",
               "numero", "tva_applicable", "agent_id", "fournisseur_id", "garage_id", "vehicule_id")
    line_columns = ("categorie_pds", "designation_pds", "montant", "prix_unitaire", "quantite",
                    "reference_pds", "bon_commande_id", "piece_detachee_id")
    rejected, imported, fiscal_flags = [], [], []
    for row in extra["bc"]:
        ident = row["numBc"]
        source_lines = lines_by_order.get(ident, [])
        try:
            supplier_id = registry["fournisseur"][row["numFr"]][0]
            agent_id = registry["agent"][row["numAg"]][0]
            key = _purchase_vehicle_key(purchase_vehicles[row["numAmB"]], "B")
            candidates = vehicle_index.get(key, [])
            if not all(key) or len(candidates) != 1:
                raise MigrationError("Véhicule d’achat sans correspondance unique.")
            vehicle_id = registry["automobile"][candidates[0]][0]
            if not source_lines:
                raise MigrationError("Bon sans lignes dans le dump.")
            amounts = tuple(_purchase_amount(row[col]) for col in ("totalBc", "totalTtcBc", "tvaBc"))
            date = datetime.fromisoformat(str(row["dateBc"]))
            raw_modified = _text(row["dateModifBc"])
            modified = datetime.fromisoformat(raw_modified) if raw_modified and not raw_modified.startswith("0000-") else None
            lines = []
            for line in source_lines:
                part = parts[line["numAaB"]]
                description = _text(part["refAaB"])
                quantity = _int(line["nbreAaBc"], "ass_aabc.nbreAaBc")
                price = _purchase_amount(line["montantSaisiAaB"])
                total = _purchase_amount(line["totalAaBc"])
                if not description or quantity is None or quantity <= 0:
                    raise MigrationError("Description ou quantité de ligne inexploitable.")
                lines.append((_text(part["catAaB"]), description, total, price, quantity,
                              _text(part["numSerieAaB"])))
            if sum(line[2] for line in lines) != amounts[0]:
                raise MigrationError("Le total HT diffère de la somme des lignes.")
            if amounts[0] + amounts[2] != amounts[1]:
                raise MigrationError("Le total TTC diffère de la somme HT et TVA.")
            applicable = amounts[2] != 0
            if _text(row["bcht"]) in ("oui", "non") and applicable != (row["bcht"] == "non"):
                fiscal_flags.append(ident)
            values = (date, modified, *amounts, _text(row["nbBc"]), applicable,
                      agent_id, supplier_id, garage, vehicle_id)
        except KeyError:
            rejected.append({"id_source": ident, "motif": "Fournisseur, agent, véhicule ou article absent."})
            continue
        except (ValueError, InvalidOperation, MigrationError) as exc:
            rejected.append({"id_source": ident, "motif": str(exc) if isinstance(exc, MigrationError)
                             else "Montant ou date inexploitable."})
            continue

        signature = hashlib.sha256(json.dumps((values, lines), default=str).encode()).hexdigest()
        if ident in previous:
            target_id, digest = previous[ident]
            if signature != digest:
                raise MigrationError(f"Bon source modifié depuis l’import : {ident}.")
        elif apply:
            target_id = _insert_purchase_row(cursor, "bons_de_commande", headers, values)
            for line in lines:
                _insert_purchase_row(cursor, "ligne_bon_de_commande", line_columns, (*line, target_id, None))
            cursor.execute("INSERT INTO oas_legacy_reference_map VALUES (%s,%s,%s,%s,%s)",
                           (garage, "bc", ident, target_id, signature))
        else:
            imported.append(ident)
            continue
        cursor.execute(f"SELECT {', '.join(headers)} FROM bons_de_commande WHERE id = %s", (target_id,))
        if cursor.fetchone() != values:
            raise MigrationError(f"En-tête ou relation non conforme pour le bon source {ident}.")
        cursor.execute(f"SELECT {', '.join(line_columns)} FROM ligne_bon_de_commande "
                       "WHERE bon_commande_id = %s ORDER BY id", (target_id,))
        if cursor.fetchall() != [(*line, target_id, None) for line in lines]:
            raise MigrationError(f"Lignes descriptives non conformes pour le bon source {ident}.")
        imported.append(ident)
    if set(previous) - set(imported):
        raise MigrationError("Des bons déjà importés ne font plus partie du périmètre conforme.")
    print(json.dumps({"lot": "bons-commande", "ids_conformes": imported, "rejets": rejected,
                      "indicateurs_ht_a_verifier": fiscal_flags}, ensure_ascii=False))


def _purchase_vehicle_key(row: dict, suffix: str) -> tuple:
    return tuple((_text(row[column + suffix]) or "").casefold()
                 for column in ("numImAm", "chassisAm", "marqueAm", "modeleAm"))


def _purchase_amount(value: Any) -> Decimal:
    amount = Decimal(str(value))
    if not amount.is_finite() or amount.quantize(Decimal("0.01")) != amount:
        raise MigrationError("Montant incompatible avec la précision OAS.")
    return amount


def _insert_purchase_row(cursor: Any, table: str, columns: tuple, values: tuple) -> int:
    placeholders = ", ".join(["%s"] * len(columns))
    cursor.execute(f"INSERT INTO {table} ({', '.join(columns)}) VALUES ({placeholders}) RETURNING id", values)
    return cursor.fetchone()[0]


def _financial_stage(cursor: Any, garage: int, stage: str, extra: dict, apply: bool) -> None:
    source = DOCUMENT_STAGES[stage]
    target, suffix, part_table, labor_table, modified_col = FINANCIAL_STAGES[stage]
    pk = "num" + suffix
    part_columns = ("piece_id", "prix", "quantite", "taux_remise", "is_custom")
    labor_columns = ("main_doeuvre_id", "tarif_horaire", "nbre_heure", "taux_remise")
    registry = {name: _stage_registry(cursor, garage, name) for name in
                (source, "client", "automobile", "agent", "bc", "articleauto", "maindeuvre")}
    indexed = {}
    for table in (part_table, labor_table):
        index = indexed[table] = {}
        for row in extra[table]:
            index.setdefault(row[pk], []).append(row)
    previous = registry[source]
    cursor.execute(
        "SELECT column_name FROM information_schema.columns "
        "WHERE table_schema = current_schema() AND table_name = %s", (target,)
    )
    target_columns = {column for (column,) in cursor.fetchall()}
    accepted, rejected, settled = [], [], []
    for row in extra[source]:
        ident = row[pk]
        try:
            client = registry["client"][row["numCl"]][0]
            vehicle = registry["automobile"][row["numAm"]][0]
            agent = registry["agent"][row["numAg"]][0]
            cursor.execute("SELECT client_id FROM vehicules WHERE id = %s", (vehicle,))
            if cursor.fetchone() != (client,):
                raise MigrationError("Client différent du propriétaire migré.")
            order = row.get("numBc" + suffix)
            order_id = registry["bc"][_int(order, "bon de commande")][0] if _text(order) not in (None, "-", "0") else None
            date = datetime.fromisoformat(str(row["date" + suffix]))
            modified = _text(row.get(modified_col)) if modified_col else None
            modification = datetime.fromisoformat(modified) if modified and not modified.startswith("0000-") else date
            km = _float(row["kmAm" + suffix], "kilométrage")
            if km is None or km < 0:
                raise MigrationError("Kilométrage du document inexploitable.")
            base = _purchase_amount(row["total" + suffix])
            values = dict(date_creation=date, date_modification=modification, kilometrage=km,
                          montant_total=base, montant_ht=base,
                          numero=_text(row.get("nb" + suffix)) or f"LEGACY-{suffix}-{ident}",
                          statut="ACCEPTE", client_id=client, vehicule_id=vehicle, agent_id=agent,
                          garage_id=garage, bon_de_commande_id=order_id)
            if "totalTtc" + suffix in row:
                tva, stamp, total = (_purchase_amount(row[prefix + suffix])
                                     for prefix in ("tva", "timbre", "totalTtc"))
                if base + tva + stamp != total:
                    raise MigrationError("Total TTC incohérent avec HT, TVA et timbre.")
                values.update(montant_tva=tva, montant_timbre=stamp, montant_ttc=total,
                              montant_total=total, tva_applicable=tva != 0)
            if stage in ("bons-livraison", "proformas"):
                values["montant_remise_client"] = 0
            if stage == "proformas":
                values["visible_client"] = False
            if stage == "notes-prix" and "montant_timbre_paye" in target_columns:
                values["montant_timbre_paye"] = 0
            if stage in ("factures", "notes-prix"):
                if _text(row.get("payee" + suffix)) != "payee":
                    raise MigrationError("Solde historique non attesté.")
                values.update(statut="PAYEE", statut_paiement="PAYE",
                              montant_paye=values["montant_total"], reste_a_payer=0)
            pieces, labor = [], []
            line_total = Decimal(0)
            for item in indexed[part_table].get(ident, []):
                part = registry["articleauto"][item["numAa"]][0]
                price = _int(item["montantSaisiAa"], "prix de pièce")
                quantity = _int(item["nbreAa" + suffix], "quantité")
                discount = _purchase_amount(item["remiseClAa"])
                total = _purchase_amount(item["totalAa" + suffix])
                if price is None or quantity is None or quantity <= 0 or not 0 <= discount <= 100:
                    raise MigrationError("Prix, quantité ou remise de pièce incompatible.")
                if price * quantity * (1 - discount / 100) != total:
                    raise MigrationError("Le calcul OAS ne restitue pas le total de la pièce.")
                line_total += total
                pieces.append((part, price, quantity, discount, False))
            for item in indexed[labor_table].get(ident, []):
                labor_id = registry["maindeuvre"][item["numMe"]][0]
                hours = _int(item["heureMe" + suffix], "durée de prestation")
                total = _purchase_amount(item["totalMe" + suffix])
                if not hours or hours < 0 or total % hours:
                    raise MigrationError("Durée ou tarif historique de la prestation incompatible.")
                line_total += total
                labor.append((labor_id, int(total / hours), hours, 0))
            if not (pieces or labor) or line_total != base:
                raise MigrationError("Lignes absentes ou somme des lignes différente du total HT.")
        except (KeyError, ValueError, InvalidOperation, MigrationError) as exc:
            rejected.append({"id_source": ident, "motif": str(exc) if isinstance(exc, MigrationError)
                             else "Référence, date ou montant inexploitable."})
            continue
        digest = hashlib.sha256(json.dumps((values, pieces, labor), default=str).encode()).hexdigest()
        if ident in previous:
            target_id, recorded = previous[ident]
            if digest != recorded:
                raise MigrationError(f"Données source modifiées dans {source}, ID {ident}.")
        elif apply:
            cursor.execute("SELECT nextval('facturation_seq')")
            target_id = cursor.fetchone()[0]
            _insert_purchase_row(cursor, target, ("id", *values), (target_id, *values.values()))
            for table, columns, lines in (("lignes_facturation_piece", part_columns, pieces),
                                           ("lignes_facturation_main_doeuvre", labor_columns, labor)):
                for line in lines:
                    _insert_purchase_row(cursor, table, ("facturation_id", *columns), (target_id, *line))
            cursor.execute("INSERT INTO oas_legacy_reference_map VALUES (%s,%s,%s,%s,%s)",
                           (garage, source, ident, target_id, digest))
        else:
            accepted.append(ident)
            continue
        cursor.execute(f"SELECT {', '.join(values)} FROM {target} WHERE id = %s", (target_id,))
        if cursor.fetchone() != tuple(values.values()):
            raise MigrationError(f"Relecture non conforme dans {source}, ID {ident}.")
        for table, columns, lines in (("lignes_facturation_piece", part_columns, pieces),
                                       ("lignes_facturation_main_doeuvre", labor_columns, labor)):
            cursor.execute(f"SELECT {', '.join(columns)} FROM {table} WHERE facturation_id = %s ORDER BY id",
                           (target_id,))
            if cursor.fetchall() != lines:
                raise MigrationError(f"Lignes non conformes dans {source}, ID {ident}.")
        accepted.append(ident)
        if stage in ("factures", "notes-prix"):
            settled.append(ident)
    if set(previous) - set(accepted):
        raise MigrationError(f"Périmètre modifié après import de {source}.")
    print(json.dumps({"lot": stage, "ids_conformes": accepted, "rejets": rejected,
                      "soldes_selon_statut_historique": settled}, ensure_ascii=False))


def _exit_stage(cursor: Any, garage: int, tables: dict, extra: dict, apply: bool) -> None:
    registry = {name: _stage_registry(cursor, garage, name)
                for name in ("bs", "client", "agent", "automobile", "articleauto", "maindeuvre")}
    vehicles = {}
    for row in tables["automobile"]:
        plate = (_text(row["numImAm"]) or "").casefold()
        vehicles.setdefault((row["numCl"], plate), []).append(row["numAm"])
    catalog = {row["numAa"]: row for row in tables["articleauto"]}
    purchase = {row["numAaB"]: row for row in extra["articleauto_bc"]}
    related = {name: {} for name in ("ass_aabs", "ass_mebs")}
    for name, group in related.items():
        for row in extra[name]:
            group.setdefault(row["numBs"], []).append(row)
    header_columns = ("date", "date_validation", "reference", "remarque", "statut", "agent_emetteur_id",
                      "agent_validateur_id", "client_id", "garage_id", "vehicule_id", "montant_total",
                      "montant_total_pieces", "montant_total_main_doeuvre")
    pieces_columns = ("piece_id", "prix", "quantite", "type_ligne", "montant_total", "taux_remise")
    labor_columns = ("main_doeuvre_id", "description_snapshot", "nbre_heure", "tarif_horaire",
                     "montant_total", "taux_remise")
    accepted, rejected = [], []
    for row in extra["bs"]:
        ident = row["numBS"]
        try:
            client = registry["client"][row["numCl"]][0]
            agent = registry["agent"][row["numAg"]][0]
            candidates = vehicles.get((row["numCl"], (_text(row["numImAm"]) or "").casefold()), [])
            if len(candidates) != 1:
                raise MigrationError("Véhicule du client non identifié de manière unique.")
            vehicle = registry["automobile"][candidates[0]][0]
            state = (_text(row["validBS"]) or "").casefold()
            if state not in ("valide", "en cours"):
                raise MigrationError("Statut de sortie inconnu.")
            validator = registry["agent"][row["numAgV"]][0] if _text(row["numAgV"]) not in (None, "0") else None
            date = datetime.fromisoformat(str(row["dateBs"]))
            raw = _text(row["dateValid"])
            validated = datetime.fromisoformat(raw) if raw and not raw.startswith("0000-") else None
            pieces, labor = [], []
            for line in related["ass_aabs"].get(ident, []):
                key = line["numAaBs"]
                typ = _piece_type(line["typeAaBs"], ident)
                catalog_row = catalog.get(key)
                purchase_row = purchase.get(key)
                if not catalog_row or _piece_type(catalog_row["typeAa"], key) != typ:
                    raise MigrationError("Pièce de sortie sans identité confirmée au catalogue.")
                if purchase_row and _piece_type(purchase_row["typeAaB"], key) == typ:
                    raise MigrationError("Référence de sortie ambiguë entre les deux sources.")
                piece = registry["articleauto"][key][0]
                price = _int(line["montantSaisiAaBs"], "prix")
                quantity = _int(line["nbreAaBs"], "quantité")
                discount = _purchase_amount(line["remiseFrAaBs"])
                total = _purchase_amount(line["totalAaBs"])
                if price is None or not quantity or quantity < 0 or not 0 <= discount <= 100:
                    raise MigrationError("Montant ou quantité de sortie incompatible.")
                if price * quantity * (1 - discount / 100) != total:
                    raise MigrationError("Total de ligne de sortie incompatible avec le calcul OAS.")
                pieces.append((piece, price, quantity, "PIECE", total, discount))
            for line in related["ass_mebs"].get(ident, []):
                labor_id = registry["maindeuvre"][line["numMe"]][0]
                hours = _int(line["dureeMeBs"], "durée")
                rate = _int(line["tarifMeBs"], "tarif")
                total = _purchase_amount(line["totalMeBs"])
                if not hours or rate is None or hours * rate != total:
                    raise MigrationError("Total de prestation de sortie incompatible.")
                labor.append((labor_id, _text(line["descriptionMeBs"]), hours, rate, total, 0))
            if not (pieces or labor):
                raise MigrationError("Bon de sortie sans lignes.")
            part_total = sum(line[4] for line in pieces)
            labor_total = sum(line[4] for line in labor)
            values = (date, validated, f"LEGACY-BS-{ident}", _text(row["remarque"]),
                      "VALIDE" if state == "valide" else "EN_ATTENTE", agent, validator,
                      client, garage, vehicle, part_total + labor_total, part_total, labor_total)
        except (InvalidOperation, KeyError, ValueError, MigrationError) as exc:
            rejected.append({"id_source": ident, "motif": str(exc) if isinstance(exc, MigrationError)
                             else "Référence, date ou montant inexploitable."})
            continue
        digest = hashlib.sha256(json.dumps((values, pieces, labor), default=str).encode()).hexdigest()
        if ident in registry["bs"]:
            target_id, recorded = registry["bs"][ident]
            if digest != recorded:
                raise MigrationError(f"Source du bon de sortie {ident} modifiée.")
        elif apply:
            target_id = _insert_purchase_row(cursor, "bons_de_sortie", header_columns, values)
            for table, columns, lines in (("lignes_bon_de_sortie_piece", pieces_columns, pieces),
                                           ("lignes_bon_de_sortie_main_doeuvre", labor_columns, labor)):
                for line in lines:
                    _insert_purchase_row(cursor, table, ("bon_de_sortie_id", *columns), (target_id, *line))
            cursor.execute("INSERT INTO oas_legacy_reference_map VALUES (%s,%s,%s,%s,%s)",
                           (garage, "bs", ident, target_id, digest))
        else:
            accepted.append(ident)
            continue
        cursor.execute(f"SELECT {', '.join(header_columns)} FROM bons_de_sortie WHERE id = %s", (target_id,))
        if cursor.fetchone() != values:
            raise MigrationError(f"Bon de sortie non conforme : {ident}.")
        for table, columns, lines in (("lignes_bon_de_sortie_piece", pieces_columns, pieces),
                                       ("lignes_bon_de_sortie_main_doeuvre", labor_columns, labor)):
            cursor.execute(f"SELECT {', '.join(columns)} FROM {table} WHERE bon_de_sortie_id = %s ORDER BY id",
                           (target_id,))
            if cursor.fetchall() != lines:
                raise MigrationError(f"Lignes de sortie non conformes : {ident}.")
        accepted.append(ident)
    if set(registry["bs"]) - set(accepted):
        raise MigrationError("Périmètre des bons de sortie modifié.")
    print(json.dumps({"lot": "bons-sortie", "ids_conformes": accepted, "rejets": rejected}, ensure_ascii=False))


PURCHASE_TAX_STAGES = {
    "tva-achats": ("factures_achetees", "date_facture", "dateFact", "tvaFact", "numero_facture", "numFact"),
    "tva-avoirs-achats": ("avoirs_tva_achetee", "date_operation", "date", "tva", "designation", "designation"),
}


def _purchase_tax_stage(cursor: Any, garage: int, stage: str, extra: dict, apply: bool) -> None:
    source = DOCUMENT_STAGES[stage]
    table, date_col, raw_date, raw_amount, text_col, raw_text = PURCHASE_TAX_STAGES[stage]
    previous = _stage_registry(cursor, garage, source)
    columns = (date_col, "montant_tva", text_col, "garage_id")
    accepted, rejected = [], []
    for row in extra[source]:
        ident = row["id"]
        try:
            date = datetime.fromisoformat(str(row[raw_date])).date()
            amount = _purchase_amount(row[raw_amount])
            label = _text(row[raw_text])
            if not label or len(label) > 255:
                raise MigrationError("Libellé fiscal incompatible.")
        except (ValueError, InvalidOperation, MigrationError):
            rejected.append({"id_source": ident, "motif": "Date, montant ou libellé fiscal inexploitable."})
            continue
        values = (date, amount, label, garage)
        signature = hashlib.sha256(json.dumps(values, default=str).encode()).hexdigest()
        if ident in previous:
            target_id, digest = previous[ident]
            if digest != signature:
                raise MigrationError(f"Ligne fiscale source modifiée : {source}/{ident}.")
        elif apply:
            now = datetime.now(timezone.utc).replace(tzinfo=None)
            target_id = _insert_purchase_row(cursor, table, (*columns, "created_at", "updated_at"),
                                             (*values, now, now))
            cursor.execute("INSERT INTO oas_legacy_reference_map VALUES (%s,%s,%s,%s,%s)",
                           (garage, source, ident, target_id, signature))
        else:
            accepted.append(ident)
            continue
        cursor.execute(f"SELECT {', '.join(columns)} FROM {table} WHERE id = %s", (target_id,))
        if cursor.fetchone() != values:
            raise MigrationError(f"Valeurs fiscales non conformes : {source}/{ident}.")
        accepted.append(ident)
    if set(previous) - set(accepted):
        raise MigrationError(f"Périmètre modifié après import de {source}.")
    print(json.dumps({"lot": stage, "ids_conformes": accepted, "rejets": rejected}, ensure_ascii=False))


def _run_document_stage(cursor: Any, garage: int, stage: str, tables: dict, extra: dict, apply: bool) -> None:
    if stage == "bons-commande":
        _purchase_stage(cursor, garage, tables, extra, apply)
    elif stage in PURCHASE_TAX_STAGES:
        _purchase_tax_stage(cursor, garage, stage, extra, apply)
    elif stage == "bons-sortie":
        _exit_stage(cursor, garage, tables, extra, apply)
    elif stage in FINANCIAL_STAGES:
        _financial_stage(cursor, garage, stage, extra, apply)
    else:
        _document_stage(cursor, garage, stage, extra[DOCUMENT_STAGES[stage]], apply)


def _run_reference_stage(args: Any, tables: dict) -> None:
    if not args.postgres_dsn or not args.garage_id or args.garage_id <= 0:
        raise MigrationError("Fournir OAS_PG_DSN et un --garage-id positif.")
    import psycopg

    stages = [*REFERENCE_STAGES, *DOCUMENT_STAGES]
    extra = _read_document_sources(args.dump) if args.stage in DOCUMENT_STAGES else {}
    with psycopg.connect(args.postgres_dsn) as connection, connection.cursor() as cursor:
        if args.apply:
            cursor.execute("SELECT pg_advisory_xact_lock(1694180732)")
            cursor.execute("LOCK TABLE garages, fournisseurs, main_doeuvre, categorie_main_doeuvre, categories, depots, depot_categories, pieces_detachees, users, clients, vehicules, agents, devis_previsionnels, bons_de_commande, ligne_bon_de_commande "
                           "IN SHARE ROW EXCLUSIVE MODE")
            cursor.execute(
                "CREATE TABLE IF NOT EXISTS oas_legacy_reference_map ("
                "garage_id bigint NOT NULL, source_table text NOT NULL, source_id bigint NOT NULL, "
                "target_id bigint NOT NULL, source_hash text NOT NULL, "
                "PRIMARY KEY (garage_id, source_table, source_id), UNIQUE (source_table, target_id))")
        else:
            cursor.execute("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ READ ONLY")
        _validate_target_schema(cursor)
        cursor.execute("SELECT id FROM garages WHERE id = %s", (args.garage_id,))
        if cursor.fetchone() is None:
            raise MigrationError("Garage cible absent.")
        for prior_stage in stages[:stages.index(args.stage)]:
            prior_source = (REFERENCE_STAGES[prior_stage][0] if prior_stage in REFERENCE_STAGES
                            else DOCUMENT_STAGES[prior_stage])
            cursor.execute("SELECT to_regclass('oas_legacy_reference_map')")
            if cursor.fetchone()[0] is None:
                raise MigrationError(f"Appliquer d’abord le lot {prior_stage}.")
            cursor.execute("SELECT 1 FROM oas_legacy_reference_map WHERE garage_id = %s "
                           "AND source_table = %s LIMIT 1", (args.garage_id, prior_source))
            if cursor.fetchone() is None:
                completed = _stage_registry(cursor, args.garage_id, f"lot:{prior_source}")
                if 0 not in completed:
                    raise MigrationError(f"Appliquer d’abord le lot {prior_stage}.")
            if prior_stage in REFERENCE_STAGES:
                _reference_stage(cursor, tables, args.garage_id, prior_stage, False)
            else:
                _run_document_stage(cursor, args.garage_id, prior_stage, tables, extra, False)
        if args.stage in REFERENCE_STAGES:
            _reference_stage(cursor, tables, args.garage_id, args.stage, args.apply)
        else:
            _run_document_stage(cursor, args.garage_id, args.stage, tables, extra, args.apply)
        if args.apply:
            source = (REFERENCE_STAGES[args.stage][0] if args.stage in REFERENCE_STAGES
                      else DOCUMENT_STAGES[args.stage])
            cursor.execute("INSERT INTO oas_legacy_reference_map VALUES (%s,%s,0,%s,%s) "
                           "ON CONFLICT (garage_id,source_table,source_id) DO NOTHING",
                           (args.garage_id, f"lot:{source}", args.garage_id, "lot vérifié"))


def _scope_report(path: Path) -> None:
    source = path.read_text(encoding="utf-8")
    counts = Counter()
    archives = {"rapport_fact": [], "recu": [], "detail_recu_client": [], "timbresn": [], "tvasn": []}
    archive_columns = {
        "rapport_fact": ("id", "dateRapport", "montant"),
        "recu": ("numRecu", "dateDebut", "dateFin", "montant", "montantPayee", "etat"),
        "detail_recu_client": ("id", "numRecu", "datePayee", "montant"),
        "timbresn": ("numTimbresn", "timbre"),
        "tvasn": ("numTvasn", "taux"),
    }
    for name, columns, rows in _dump_inserts(source):
        counts[name] += len(rows)
        if name in archives:
            indexes = [columns.index(column) for column in archive_columns[name]]
            archives[name].extend(
                dict(zip(archive_columns[name], (row[index] for index in indexes), strict=True))
                for row in rows)
    excluded = {
        "gerer": "Mouvements de stock exclus.",
        "rapport_fact": "Rapports historiques archivés, sans écriture dans les reports TVA OAS.",
        "devis": "Devis détaillés exclus.",
        "ass_aade": "Lignes de devis exclues.",
        "ass_mede": "Lignes de devis exclues.",
        "recu": "Affectations de paiement non établies.",
        "recu_client": "Table vide dans le dump.",
        "detail_recu_client": "Affectations de paiement non établies.",
        "timbresn": "Paramètre fiscal historique.",
        "tvasn": "Paramètre fiscal historique.",
        "test": "Table sans fonction métier établie.",
    }
    covered = SOURCE_TABLES | set(DOCUMENT_STAGES.values()) | set(PURCHASE_SOURCES)
    covered |= {name for spec in FINANCIAL_STAGES.values() for name in spec[2:4]}
    result = []
    for name in sorted(_declared_tables(source)):
        if name in excluded:
            status, reason = "hors import", excluded[name]
        elif name in covered:
            status, reason = "traité par un lot", None
        else:
            status, reason = "à mapper", "Destination ou interprétation fiscale à confirmer."
        entry = {"table": name, "lignes": counts[name], "statut": status, "motif": reason}
        if name in archives:
            entry["archive"] = archives[name]
        result.append(entry)
    print(json.dumps(result, ensure_ascii=False, indent=2))


def main() -> int:
    parser = argparse.ArgumentParser(description="Transfère les cinq tables de l'ancien dump MySQL vers PostgreSQL.")
    parser.add_argument("--dump", type=Path, required=True, help="Chemin du dump SQL MySQL/MariaDB.")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--apply", action="store_true", help="Applique le lot sélectionné avec --stage.")
    mode.add_argument("--check-target", action="store_true", help="Vérifie le schéma cible des cinq tables en lecture seule.")
    mode.add_argument("--scope-report", action="store_true", help="État de couverture de chaque table, hors ligne.")
    mode.add_argument("--inventory", action="store_true", help="Inventorie toutes les tables, colonnes et lignes source sans connexion à PostgreSQL.")
    mode.add_argument("--client-duplicate-report", action="store_true",
                      help="Produit le rapport JSON des clients candidats au doublon, hors ligne.")
    parser.add_argument("--postgres-dsn", default=os.getenv("OAS_PG_DSN"), help="DSN PostgreSQL (ou variable OAS_PG_DSN).")
    parser.add_argument("--garage-id", type=int, help="Garage cible des pièces et fournisseurs; obligatoire avec --apply.")
    parser.add_argument("--category-map", type=Path, help="JSON facultatif pour les types de pièces legacy; les catégories se rapprochent par nom exact.")
    parser.add_argument("--stage", choices=[*REFERENCE_STAGES, *DOCUMENT_STAGES], help="Lot progressif à vérifier ou à appliquer.")
    parser.add_argument("--vehicle-report", action="store_true", help="Affiche les décisions véhicules en JSON, sans connexion cible.")
    args = parser.parse_args()

    try:
        if args.scope_report:
            _scope_report(args.dump)
            return 0
        if args.inventory:
            _inventory_dump(args.dump)
            return 0
        tables = read_legacy_dump(args.dump)
        if args.client_duplicate_report:
            report = _client_duplicate_report(tables["client"], args.dump.name)
            print(json.dumps(report, ensure_ascii=False, indent=2))
            return 0
        if args.stage and not args.vehicle_report:
            _run_reference_stage(args, tables)
            return 0
        if args.apply:
            raise MigrationError("Sélectionner un lot progressif avec --stage pour écrire.")
        tables["automobile"], vehicle_report = _prepare_vehicles(tables)
        if args.vehicle_report:
            print(json.dumps(vehicle_report, ensure_ascii=False, indent=2))
            return 0
        for status in ("écarté", "corrigé"):
            count = sum(item["statut"] == status for item in vehicle_report)
            print(f"Véhicules · {status} : {count} (détail avec --vehicle-report)")
        overrides = _load_category_overrides(args.category_map)
        blockers = _source_blockers(tables, overrides["piece_types"])
        for column in ("emailCl", "telCl"):
            print(f"{column} : {_duplicates(tables['client'], column)} remplacements prévus.")
        print("Dump analysé (seules les 5 tables couvertes sont retenues) :")
        for name in sorted(SOURCE_TABLES):
            print(f"  {name}: {len(tables[name])} lignes")
        if blockers:
            print("Points bloquants à résoudre avant transfert :")
            for blocker in blockers:
                print(f"  - {blocker}")
        if args.check_target:
            if not args.postgres_dsn:
                raise MigrationError("Fournir --postgres-dsn ou OAS_PG_DSN pour --check-target.")
            if not args.garage_id or args.garage_id <= 0:
                raise MigrationError("--garage-id est obligatoire avec --check-target.")
            try:
                import psycopg
            except ImportError:
                raise MigrationError('Dépendance absente : installer `psycopg[binary]` avec `python -m pip install "psycopg[binary]"`.') from None
            with psycopg.connect(args.postgres_dsn) as connection:
                with connection.cursor() as cursor:
                    cursor.execute("SET TRANSACTION READ ONLY")
                    target_columns = _target_column_sets(cursor)
                    _validate_target_schema(cursor)
                    _validate_sequences(cursor)
                    cursor.execute("SELECT id FROM garages WHERE id = %s", (args.garage_id,))
                    if not cursor.fetchone():
                        raise MigrationError(f"Le garage {args.garage_id} n'existe pas dans la base cible.")
                    _, missing_piece_categories = _resolve_categories(
                        cursor, tables["articleauto"], "catAa", "categories", args.garage_id, "Pièces")
                    _, missing_labor_categories = _resolve_categories(
                        cursor, tables["maindeuvre"], "catMe", "categorie_main_doeuvre", args.garage_id, "Main-d'œuvre")
            print(f"Catégories exactes à créer pendant le transfert : pièces={len(missing_piece_categories)}, main-d'œuvre={len(missing_labor_categories)}.")
            print("Schéma cible, séquences, garage et correspondances exactes vérifiés en lecture seule.")
            if blockers:
                print("Le transfert reste bloqué par les problèmes de données listés ci-dessus.")
            return 0
        print("Mode aperçu : aucune connexion à PostgreSQL et aucune écriture.")
        return 0
    except (MigrationError, OSError, UnicodeError) as exc:
        print(f"ERREUR: {exc}", file=sys.stderr)
        return 2
    except Exception as exc:
        # Do not include row values or a DSN in logs; DB exceptions may contain them.
        print(f"ERREUR: transfert annulé ({type(exc).__name__}). Vérifier le schéma, les contraintes et les logs PostgreSQL.", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
