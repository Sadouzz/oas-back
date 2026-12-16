import copy
import unittest

from migrate_legacy_mysql_dump import _client_duplicate_report


class ClientDuplicateReportTest(unittest.TestCase):
    def test_groups_shared_contacts_without_merging_records(self):
        clients = [
            {
                "numCl": 10,
                "codeCl": "C-10",
                "nomCl": "Awa Ndiaye",
                "telCl": "+221 77 000 00 10",
                "emailCl": "awa@example.test",
            },
            {
                "numCl": 11,
                "codeCl": "-",
                "nomCl": "Mamadou Ndiaye",
                "telCl": " +221 77 000 00 10 ",
                "emailCl": " AWA@EXAMPLE.TEST ",
            },
            {"numCl": 12, "codeCl": "C-12", "nomCl": "Fatou Fall", "telCl": None, "emailCl": None},
        ]
        original = copy.deepcopy(clients)

        report = _client_duplicate_report(clients, "clients.sql")

        self.assertEqual(report["source"], {"fichier": "clients.sql", "table": "client", "lignes": 3})
        self.assertEqual(report["synthese"]["clients_candidats_distincts"], 2)
        self.assertEqual(report["synthese"]["groupes_par_type"]["email_partage"], 1)
        self.assertEqual(report["synthese"]["groupes_par_type"]["telephone_partage"], 1)
        self.assertEqual(report["synthese"]["groupes_par_type"]["code_client_duplique"], 0)
        self.assertEqual(report["synthese"]["groupes_total"], 2)
        self.assertEqual(clients, original)

        email_group = next(group for group in report["groupes"] if group["type"] == "email_partage")
        self.assertEqual(email_group["valeur_normalisee"], "awa@example.test")
        self.assertEqual(email_group["ids_source"], ["10", "11"])
        self.assertFalse(report["methode"]["action_automatique"].startswith("fusion"))

    def test_reports_repeated_source_id_and_client_code(self):
        clients = [
            {"numCl": 42, "codeCl": "AB-42", "nomCl": "Client A", "telCl": None, "emailCl": None},
            {"numCl": "42", "codeCl": "ab-42", "nomCl": "Client B", "telCl": None, "emailCl": None},
        ]

        report = _client_duplicate_report(clients, "clients.sql")

        self.assertEqual(report["synthese"]["groupes_par_type"]["identifiant_source_duplique"], 1)
        self.assertEqual(report["synthese"]["groupes_par_type"]["code_client_duplique"], 1)
        self.assertEqual(report["synthese"]["clients_candidats_distincts"], 1)


if __name__ == "__main__":
    unittest.main()
