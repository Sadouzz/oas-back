package sn.oas.facturation.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Supprime au démarrage les anciens avoirs TTC / HT orphelins (sans facture ni note de prix)
 * issus d'anciennes saisies libres, puis applique la contrainte NOT NULL sur les clés étrangères.
 */
@Component
@Order(0)
@RequiredArgsConstructor
@Slf4j
public class AvoirOrphelinCleanupRunner implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        String[] cleanupSql = {
                // Suppression des lignes rattachées aux anciens AvoirTTC sans facture_id
                "DELETE FROM ligne_facturation_piece_dates_source WHERE ligne_facturation_piece_id IN ("
                        + "SELECT lp.id FROM lignes_facturation_piece lp "
                        + "JOIN avoirs_ttc a ON lp.facturation_id = a.id WHERE a.facture_id IS NULL)",
                "DELETE FROM lignes_facturation_piece WHERE facturation_id IN ("
                        + "SELECT id FROM avoirs_ttc WHERE facture_id IS NULL)",
                "DELETE FROM lignes_facturation_main_doeuvre WHERE facturation_id IN ("
                        + "SELECT id FROM avoirs_ttc WHERE facture_id IS NULL)",
                "DELETE FROM avoirs_ttc WHERE facture_id IS NULL",

                // Suppression des lignes rattachées aux anciens AvoirHT sans note_de_prix_id
                "DELETE FROM ligne_facturation_piece_dates_source WHERE ligne_facturation_piece_id IN ("
                        + "SELECT lp.id FROM lignes_facturation_piece lp "
                        + "JOIN avoirs_ht a ON lp.facturation_id = a.id WHERE a.note_de_prix_id IS NULL)",
                "DELETE FROM lignes_facturation_piece WHERE facturation_id IN ("
                        + "SELECT id FROM avoirs_ht WHERE note_de_prix_id IS NULL)",
                "DELETE FROM lignes_facturation_main_doeuvre WHERE facturation_id IN ("
                        + "SELECT id FROM avoirs_ht WHERE note_de_prix_id IS NULL)",
                "DELETE FROM avoirs_ht WHERE note_de_prix_id IS NULL",

                // Verrouillage NOT NULL une fois les orphelins purgés
                "ALTER TABLE avoirs_ttc ALTER COLUMN facture_id SET NOT NULL",
                "ALTER TABLE avoirs_ht ALTER COLUMN note_de_prix_id SET NOT NULL"
        };

        for (String sql : cleanupSql) {
            try {
                jdbcTemplate.execute(sql);
            } catch (Exception e) {
                log.debug("Nettoyage avoirs orphelins ignoré ({}): {}", sql, e.getMessage());
            }
        }
    }
}
