Auteur : Codex | Date : 2026-12-02 | Action : documenter l’encaissement par reçu client avant la livraison

# Règlement d'une facture dans le workflow OR

## Facture émise

La conversion d'un bon de livraison en facture crée une facture avec son solde restant à payer. Le fait d'atteindre l'étape Facturation de l'ordre de réparation ne vaut pas paiement.

## Enregistrer un versement depuis l'OR

À l'étape Facturation, l'agent peut verser le montant restant dû sur le reçu du client. Le backend impute le versement aux documents impayés du plus ancien au plus récent. Un versement par solde prépayé couvre uniquement les factures. Si une dette plus ancienne absorbe tout ou partie du montant et que la facture de l'OR reste impayée, l'écran affiche le résultat et reste à l'étape Facturation.

Quand la facture de l'OR est soldée, l'écran poursuit vers la livraison. La restitution du véhicule reste une action distincte avec signature et durée de garantie.

## Poursuivre sans paiement

L'agent peut aussi choisir explicitement de passer à la livraison sans encaisser. Cette action ne crée aucun reçu et ne change pas le montant payé ni le reste à payer. La facture reste impayée ou partiellement payée. Le backend autorise la restitution si l'ordre est à l'étape Facturation ou Prêt à livrer, que le BL et la facture existent et que les justificatifs de restitution requis sont fournis ; le règlement n'est pas une condition de livraison.

## Encaissements partiels

L'action d'encaissement depuis la liste des factures conserve la possibilité d'enregistrer un versement partiel sur le reçu client. Le formulaire affiche les reçus antérieurs et permet d'appliquer directement le solde prépayé disponible, dans la limite du reste dû.

Pour les notes de prix, chaque règlement direct est enregistré comme une tranche distincte dans `paiements_notes_de_prix`. L'historique de ces tranches est visible dans les formulaires d'encaissement, y compris depuis l'étape Paiement de l'OR. Le bouton de paiement par solde prépayé applique `min(solde disponible, reste à payer)`; la note, le mouvement du portefeuille et la tranche sont mis à jour dans une transaction. Les versements imputés via le reçu client figurent dans le détail de ce reçu.
