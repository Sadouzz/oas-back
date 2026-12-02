-- Rattachement obligatoire des AvoirTTC aux Factures et des AvoirHT aux Notes de prix
-- + suppression des anciens avoirs orphelins sans document d'origine.

ALTER TABLE avoirs_ttc ADD COLUMN IF NOT EXISTS facture_id BIGINT REFERENCES factures(id);
ALTER TABLE avoirs_ht ADD COLUMN IF NOT EXISTS note_de_prix_id BIGINT REFERENCES notes_de_prix(id);
ALTER TABLE lignes_facturation_piece ADD COLUMN IF NOT EXISTS ligne_source_id BIGINT;
ALTER TABLE lignes_facturation_main_doeuvre ADD COLUMN IF NOT EXISTS ligne_source_id BIGINT;

DELETE FROM ligne_facturation_piece_dates_source
WHERE ligne_facturation_piece_id IN (
    SELECT lp.id FROM lignes_facturation_piece lp
    JOIN avoirs_ttc a ON lp.facturation_id = a.id
    WHERE a.facture_id IS NULL
);
DELETE FROM lignes_facturation_piece WHERE facturation_id IN (SELECT id FROM avoirs_ttc WHERE facture_id IS NULL);
DELETE FROM lignes_facturation_main_doeuvre WHERE facturation_id IN (SELECT id FROM avoirs_ttc WHERE facture_id IS NULL);
DELETE FROM avoirs_ttc WHERE facture_id IS NULL;

DELETE FROM ligne_facturation_piece_dates_source
WHERE ligne_facturation_piece_id IN (
    SELECT lp.id FROM lignes_facturation_piece lp
    JOIN avoirs_ht a ON lp.facturation_id = a.id
    WHERE a.note_de_prix_id IS NULL
);
DELETE FROM lignes_facturation_piece WHERE facturation_id IN (SELECT id FROM avoirs_ht WHERE note_de_prix_id IS NULL);
DELETE FROM lignes_facturation_main_doeuvre WHERE facturation_id IN (SELECT id FROM avoirs_ht WHERE note_de_prix_id IS NULL);
DELETE FROM avoirs_ht WHERE note_de_prix_id IS NULL;

ALTER TABLE avoirs_ttc ALTER COLUMN facture_id SET NOT NULL;
ALTER TABLE avoirs_ht ALTER COLUMN note_de_prix_id SET NOT NULL;
