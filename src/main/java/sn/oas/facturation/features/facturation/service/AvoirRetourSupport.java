package sn.oas.facturation.features.facturation.service;

import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Component;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.facturation.data.entity.Facturation;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationMainDoeuvre;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationPiece;
import sn.oas.facturation.features.facturation.data.enums.StatutFacturation;
import sn.oas.facturation.features.facturation.dto.DocumentRetournableResponseDto;
import sn.oas.facturation.features.facturation.dto.LigneFacturationMainDoeuvreRequest;
import sn.oas.facturation.features.facturation.dto.LigneFacturationPieceRequest;
import sn.oas.facturation.features.facture.data.entity.Facture;
import sn.oas.facturation.features.facture.repository.FactureRepository;
import sn.oas.facturation.features.noteDePrix.data.entity.NoteDePrix;
import sn.oas.facturation.features.noteDePrix.repository.NoteDePrixRepository;
import sn.oas.facturation.features.ordreReparation.data.entity.OrdreReparation;
import sn.oas.facturation.features.piecedetache.data.entity.PDP;
import sn.oas.facturation.features.piecedetache.data.entity.PieceDetache;
import sn.oas.facturation.features.piecedetache.data.entity.PieceMouvement;
import sn.oas.facturation.features.piecedetache.data.enums.TypeMouvement;
import sn.oas.facturation.features.piecedetache.repository.PieceDetacheRepository;
import sn.oas.facturation.features.piecedetache.repository.PieceMouvementRepository;
import sn.oas.facturation.features.recu.data.entity.Recu;
import sn.oas.facturation.features.recu.dto.DocumentRecuDto;
import sn.oas.facturation.features.recu.repository.RecuRepository;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;
import sn.oas.facturation.shared.exception.BadRequestException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Règles métier partagées par AvoirTTC (sur Facture) et AvoirHT (sur NoteDePrix) :
 * résolution des lignes d'origine, contrôle des quantités restantes retournables,
 * verrouillage des prix/remises d'origine, mouvements de stock PDP et synchronisation du reçu client.
 */
@Component
@RequiredArgsConstructor
public class AvoirRetourSupport {

    private final PieceDetacheRepository pieceDetacheRepository;
    private final PieceMouvementRepository pieceMouvementRepository;
    private final FactureRepository factureRepository;
    private final NoteDePrixRepository noteDePrixRepository;
    private final RecuRepository recuRepository;

    public record LignesRetourCalculees(
            List<LigneFacturationPiece> lignesPieces,
            List<LigneFacturationMainDoeuvre> lignesMainDoeuvres,
            BigDecimal piecesNet,
            BigDecimal mainDoeuvreNet
    ) {
    }

    public Client resolveClient(Facturation doc) {
        if (doc.getClient() != null) return doc.getClient();
        OrdreReparation o = doc.getOrdreReparation();
        if (o != null) {
            if (o.getClient() != null) return o.getClient();
            if (o.getVehicule() != null && o.getVehicule().getClient() != null) return o.getVehicule().getClient();
        }
        if (doc.getVehicule() != null && doc.getVehicule().getClient() != null) {
            return doc.getVehicule().getClient();
        }
        return null;
    }

    public Vehicule resolveVehicule(Facturation doc) {
        if (doc.getVehicule() != null) return doc.getVehicule();
        if (doc.getOrdreReparation() != null) return doc.getOrdreReparation().getVehicule();
        return null;
    }

    public Map<Long, Integer> calculerQuantitesPiecesDejaRetournees(
            Facturation sourceDoc,
            List<? extends Facturation> avoirsExistants) {
        Map<Long, Integer> parLigneSource = new HashMap<>();
        if (avoirsExistants == null || sourceDoc.getLignesFacturationPieces() == null) {
            return parLigneSource;
        }
        for (Facturation av : avoirsExistants) {
            if (av == null || av.getStatut() == StatutFacturation.ANNULEE || av.getLignesFacturationPieces() == null) {
                continue;
            }
            for (LigneFacturationPiece lp : av.getLignesFacturationPieces()) {
                int qte = lp.getQuantite() != null ? lp.getQuantite() : 0;
                if (qte <= 0) continue;
                Long sourceId = lp.getLigneSourceId();
                if (sourceId == null && lp.getPiece() != null && lp.getPiece().getId() != null) {
                    sourceId = sourceDoc.getLignesFacturationPieces().stream()
                            .filter(s -> s.getPiece() != null && lp.getPiece().getId().equals(s.getPiece().getId()))
                            .map(LigneFacturationPiece::getId)
                            .findFirst()
                            .orElse(null);
                }
                if (sourceId != null) {
                    parLigneSource.merge(sourceId, qte, Integer::sum);
                }
            }
        }
        return parLigneSource;
    }

    public Map<Long, Integer> calculerHeuresMoDejaRetournees(
            Facturation sourceDoc,
            List<? extends Facturation> avoirsExistants) {
        Map<Long, Integer> parLigneSource = new HashMap<>();
        if (avoirsExistants == null || sourceDoc.getLignesFacturationMainDoeuvres() == null) {
            return parLigneSource;
        }
        for (Facturation av : avoirsExistants) {
            if (av == null || av.getStatut() == StatutFacturation.ANNULEE || av.getLignesFacturationMainDoeuvres() == null) {
                continue;
            }
            for (LigneFacturationMainDoeuvre lm : av.getLignesFacturationMainDoeuvres()) {
                int h = lm.getNbreHeure() != null ? lm.getNbreHeure() : 0;
                if (h <= 0) continue;
                Long sourceId = lm.getLigneSourceId();
                if (sourceId == null && lm.getMainDoeuvre() != null && lm.getMainDoeuvre().getId() != null) {
                    sourceId = sourceDoc.getLignesFacturationMainDoeuvres().stream()
                            .filter(s -> s.getMainDoeuvre() != null && lm.getMainDoeuvre().getId().equals(s.getMainDoeuvre().getId()))
                            .map(LigneFacturationMainDoeuvre::getId)
                            .findFirst()
                            .orElse(null);
                }
                if (sourceId != null) {
                    parLigneSource.merge(sourceId, h, Integer::sum);
                }
            }
        }
        return parLigneSource;
    }

    public LignesRetourCalculees preparerEtAppliquerLignesRetour(
            Facturation sourceDoc,
            Facturation cibleAvoir,
            String typeDocMouvement,
            Agent agent,
            Vehicule vehicule,
            List<? extends Facturation> avoirsExistants,
            List<LigneFacturationPieceRequest> reqPieces,
            List<LigneFacturationMainDoeuvreRequest> reqMo) {
        return preparerLignesRetour(sourceDoc, cibleAvoir, typeDocMouvement, agent, vehicule,
                avoirsExistants, reqPieces, reqMo, true);
    }

    /**
     * Remplace les lignes d'un avoir existant par celles de la requête (liste complète voulue :
     * permet d'ajouter, retirer ou modifier des pièces / mains-d'œuvre). Seul l'écart de quantité
     * par pièce PDP est répercuté sur le stock.
     *
     * @param autresAvoirs avoirs du même document source, hors l'avoir modifié
     */
    public LignesRetourCalculees modifierLignesRetour(
            Facturation sourceDoc,
            Facturation avoir,
            String typeDocMouvement,
            Agent agent,
            List<? extends Facturation> autresAvoirs,
            List<LigneFacturationPieceRequest> reqPieces,
            List<LigneFacturationMainDoeuvreRequest> reqMo) {

        normaliserReferencesLignesAvoir(avoir, reqPieces, reqMo);
        Vehicule vehicule = resolveVehicule(avoir);

        Map<Long, Integer> anciennesQtes = new HashMap<>();
        Map<Long, PDP> pdps = new HashMap<>();
        cumulerQuantitesPdp(avoir.getLignesFacturationPieces(), anciennesQtes, pdps);

        LignesRetourCalculees calc = preparerLignesRetour(sourceDoc, avoir, typeDocMouvement, agent, vehicule,
                autresAvoirs, reqPieces, reqMo, false);

        Map<Long, Integer> nouvellesQtes = new HashMap<>();
        cumulerQuantitesPdp(calc.lignesPieces(), nouvellesQtes, pdps);

        for (Map.Entry<Long, PDP> e : pdps.entrySet()) {
            int delta = nouvellesQtes.getOrDefault(e.getKey(), 0) - anciennesQtes.getOrDefault(e.getKey(), 0);
            if (delta > 0) {
                appliquerEntreeStockRetour(e.getValue(), delta, avoir.getNumero(), typeDocMouvement,
                        sourceDoc.getNumero(), agent, vehicule, avoir.getGarage());
            } else if (delta < 0) {
                retirerStockRetour(e.getValue(), -delta, avoir, typeDocMouvement,
                        "Modification " + typeDocMouvement + " " + avoir.getNumero(), agent, vehicule);
            }
        }

        // Collections en orphanRemoval : on les vide puis on les remplit, sans changer de référence.
        if (avoir.getLignesFacturationPieces() == null) avoir.setLignesFacturationPieces(new ArrayList<>());
        if (avoir.getLignesFacturationMainDoeuvres() == null) avoir.setLignesFacturationMainDoeuvres(new ArrayList<>());
        avoir.getLignesFacturationPieces().clear();
        avoir.getLignesFacturationPieces().addAll(calc.lignesPieces());
        avoir.getLignesFacturationMainDoeuvres().clear();
        avoir.getLignesFacturationMainDoeuvres().addAll(calc.lignesMainDoeuvres());
        return calc;
    }

    /**
     * Le front peut renvoyer une ligne déjà présente sur l'avoir avec son propre {@code id} :
     * on la ramène à sa ligne source pour qu'elle soit contrôlée comme les autres.
     */
    private void normaliserReferencesLignesAvoir(Facturation avoir,
                                                 List<LigneFacturationPieceRequest> reqPieces,
                                                 List<LigneFacturationMainDoeuvreRequest> reqMo) {
        if (reqPieces != null && avoir.getLignesFacturationPieces() != null) {
            for (LigneFacturationPieceRequest req : reqPieces) {
                if (req == null || req.getLigneSourceId() != null || req.getId() == null) continue;
                avoir.getLignesFacturationPieces().stream()
                        .filter(l -> req.getId().equals(l.getId()))
                        .findFirst()
                        .ifPresent(l -> {
                            req.setId(null);
                            if (l.getLigneSourceId() != null) req.setLigneSourceId(l.getLigneSourceId());
                            else if (l.getPiece() != null) req.setPieceId(l.getPiece().getId());
                        });
            }
        }
        if (reqMo != null && avoir.getLignesFacturationMainDoeuvres() != null) {
            for (LigneFacturationMainDoeuvreRequest req : reqMo) {
                if (req == null || req.getLigneSourceId() != null || req.getId() == null) continue;
                avoir.getLignesFacturationMainDoeuvres().stream()
                        .filter(l -> req.getId().equals(l.getId()))
                        .findFirst()
                        .ifPresent(l -> {
                            req.setId(null);
                            if (l.getLigneSourceId() != null) req.setLigneSourceId(l.getLigneSourceId());
                            else if (l.getMainDoeuvre() != null) req.setMainDoeuvreId(l.getMainDoeuvre().getId());
                        });
            }
        }
    }

    private void cumulerQuantitesPdp(List<LigneFacturationPiece> lignes, Map<Long, Integer> qtes, Map<Long, PDP> pdps) {
        if (lignes == null) return;
        for (LigneFacturationPiece lp : lignes) {
            if (lp.getPiece() == null || lp.getQuantite() == null || lp.getQuantite() <= 0) continue;
            if (Hibernate.unproxy(lp.getPiece()) instanceof PDP pdp && pdp.getId() != null) {
                qtes.merge(pdp.getId(), lp.getQuantite(), Integer::sum);
                pdps.putIfAbsent(pdp.getId(), pdp);
            }
        }
    }

    private LignesRetourCalculees preparerLignesRetour(
            Facturation sourceDoc,
            Facturation cibleAvoir,
            String typeDocMouvement,
            Agent agent,
            Vehicule vehicule,
            List<? extends Facturation> avoirsExistants,
            List<LigneFacturationPieceRequest> reqPieces,
            List<LigneFacturationMainDoeuvreRequest> reqMo,
            boolean appliquerStock) {

        boolean hasPieces = reqPieces != null && !reqPieces.isEmpty();
        boolean hasMo = reqMo != null && !reqMo.isEmpty();
        if (!hasPieces && !hasMo) {
            throw new BadRequestException("L'avoir doit retourner au moins une pièce ou une main-d'œuvre.");
        }

        Map<Long, Integer> dejaRetournePieces = calculerQuantitesPiecesDejaRetournees(sourceDoc, avoirsExistants);
        Map<Long, Integer> dejaRetourneMo = calculerHeuresMoDejaRetournees(sourceDoc, avoirsExistants);
        Map<Long, Integer> demandePiecesCumul = new HashMap<>();
        Map<Long, Integer> demandeMoCumul = new HashMap<>();

        List<LigneFacturationPiece> lignesPieces = new ArrayList<>();
        List<LigneFacturationMainDoeuvre> lignesMo = new ArrayList<>();
        BigDecimal piecesNet = BigDecimal.ZERO;
        BigDecimal mainDoeuvreNet = BigDecimal.ZERO;

        if (hasPieces) {
            for (LigneFacturationPieceRequest req : reqPieces) {
                if (req == null) continue;
                if (req.getQuantite() == null || req.getQuantite() <= 0) {
                    throw new BadRequestException("La quantité retournée d'une pièce doit être strictement supérieure à 0.");
                }
                LigneFacturationPiece source = resoudreLignePieceSource(sourceDoc, req);
                int qteDemandee = req.getQuantite();
                int cumule = demandePiecesCumul.merge(source.getId(), qteDemandee, Integer::sum);
                int deja = dejaRetournePieces.getOrDefault(source.getId(), 0);
                int qteFacturee = source.getQuantite() != null ? source.getQuantite() : 0;
                int restante = Math.max(0, qteFacturee - deja);
                if (cumule > restante) {
                    String nomPiece = source.getPiece() != null ? source.getPiece().getDesignation() : source.getDesignationPds();
                    throw new BadRequestException("La quantité retournée (" + cumule
                            + ") dépasse la quantité restante retournable (" + restante
                            + ") sur le document " + sourceDoc.getNumero()
                            + (nomPiece != null ? " pour la pièce « " + nomPiece + " »." : "."));
                }

                PieceDetache pieceReelle = source.getPiece() != null
                        ? (PieceDetache) Hibernate.unproxy(source.getPiece())
                        : null;
                String designation = source.getDesignationPds();
                if ((designation == null || designation.isBlank()) && pieceReelle != null) {
                    designation = pieceReelle.getDesignation();
                }

                int prixSource = source.getPrix() != null ? source.getPrix() : 0;
                BigDecimal remiseLigne = nz(source.getTauxRemise());

                LigneFacturationPiece lfp = LigneFacturationPiece.builder()
                        .facturation(cibleAvoir)
                        .ligneSourceId(source.getId())
                        .piece(pieceReelle)
                        .isCustom(Boolean.TRUE.equals(source.getIsCustom()) || pieceReelle == null)
                        .designationPds(designation)
                        .quantite(qteDemandee)
                        .prix(prixSource)
                        .tauxRemise(remiseLigne)
                        .build();
                lignesPieces.add(lfp);

                BigDecimal brut = BigDecimal.valueOf((long) qteDemandee * prixSource);
                piecesNet = piecesNet.add(montantNet(brut, remiseLigne));

                if (appliquerStock && pieceReelle instanceof PDP pdp) {
                    appliquerEntreeStockRetour(pdp, qteDemandee, cibleAvoir.getNumero(), typeDocMouvement,
                            sourceDoc.getNumero(), agent, vehicule, cibleAvoir.getGarage());
                }
            }
        }

        if (hasMo) {
            for (LigneFacturationMainDoeuvreRequest req : reqMo) {
                if (req == null) continue;
                if (req.getNbreHeure() == null || req.getNbreHeure() <= 0) {
                    throw new BadRequestException("Le nombre d'heures retourné de main-d'œuvre doit être strictement supérieur à 0.");
                }
                LigneFacturationMainDoeuvre source = resoudreLigneMoSource(sourceDoc, req);
                int heuresDemandees = req.getNbreHeure();
                int cumule = demandeMoCumul.merge(source.getId(), heuresDemandees, Integer::sum);
                int deja = dejaRetourneMo.getOrDefault(source.getId(), 0);
                int heuresFacturees = source.getNbreHeure() != null ? source.getNbreHeure() : 0;
                int restant = Math.max(0, heuresFacturees - deja);
                if (cumule > restant) {
                    throw new BadRequestException("Le nombre d'heures retourné (" + cumule
                            + ") dépasse le nombre d'heures restant retournable (" + restant
                            + ") sur le document " + sourceDoc.getNumero() + ".");
                }

                int tarifSource = source.getTarifHoraire() != null ? source.getTarifHoraire() : 0;
                BigDecimal remiseLigne = nz(source.getTauxRemise());

                LigneFacturationMainDoeuvre lfm = LigneFacturationMainDoeuvre.builder()
                        .facturation(cibleAvoir)
                        .ligneSourceId(source.getId())
                        .mainDoeuvre(source.getMainDoeuvre())
                        .nbreHeure(heuresDemandees)
                        .tarifHoraire(tarifSource)
                        .tauxRemise(remiseLigne)
                        .build();
                lignesMo.add(lfm);

                BigDecimal brut = BigDecimal.valueOf((long) heuresDemandees * tarifSource);
                mainDoeuvreNet = mainDoeuvreNet.add(montantNet(brut, remiseLigne));
            }
        }

        if (lignesPieces.isEmpty() && lignesMo.isEmpty()) {
            throw new BadRequestException("L'avoir doit retourner au moins une pièce ou une main-d'œuvre.");
        }

        return new LignesRetourCalculees(lignesPieces, lignesMo, piecesNet, mainDoeuvreNet);
    }

    public void annulerEntreesStockAvoir(Facturation avoir, String typeDocLabel, Agent agent) {
        if (avoir.getLignesFacturationPieces() == null) return;
        Vehicule vehicule = resolveVehicule(avoir);
        for (LigneFacturationPiece lp : avoir.getLignesFacturationPieces()) {
            if (lp.getPiece() == null || lp.getQuantite() == null || lp.getQuantite() <= 0) continue;
            PieceDetache pieceReelle = (PieceDetache) Hibernate.unproxy(lp.getPiece());
            if (pieceReelle instanceof PDP pdp) {
                retirerStockRetour(pdp, lp.getQuantite(), avoir, typeDocLabel,
                        "Suppression " + typeDocLabel + " " + avoir.getNumero(), agent, vehicule);
            }
        }
    }

    /** Retire du stock magasin une quantité précédemment rentrée par un avoir. */
    private void retirerStockRetour(PDP pdp, int qte, Facturation avoir, String typeDocLabel,
                                    String motif, Agent agent, Vehicule vehicule) {
        double magasinAvant = pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0;
        double atelierAvant = pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0;
        double qteReelleAvant = pdp.getQteReelle() != null ? pdp.getQteReelle() : (magasinAvant + atelierAvant);
        if (magasinAvant < qte) {
            throw new BadRequestException("Impossible de retirer " + qte + " « " + pdp.getDesignation()
                    + " » de l'avoir " + avoir.getNumero() + " : le stock magasin est insuffisant ("
                    + magasinAvant + ").");
        }
        pdp.setStockMagasin(magasinAvant - qte);
        pdp.setQteReelle(Math.max(0.0, qteReelleAvant - qte));
        pieceDetacheRepository.save(pdp);

        pieceMouvementRepository.save(PieceMouvement.builder()
                .type(TypeMouvement.AJUSTEMENT)
                .quantite((double) qte)
                .stockMagasinAvant(magasinAvant)
                .stockAtelierAvant(atelierAvant)
                .stockMagasinApres(pdp.getStockMagasin())
                .stockAtelierApres(atelierAvant)
                .stockReelApres(pdp.getQteReelle())
                .prenom(agent != null ? agent.getFirstName() : "")
                .nom(agent != null ? agent.getLastName() : "")
                .numDocument(avoir.getNumero())
                .typeDocument(typeDocLabel)
                .numeroSerie(pdp.getReference())
                .immatriculation(vehicule != null ? vehicule.getImmatriculation() : "")
                .motif(motif)
                .piece(pdp)
                .agent(agent)
                .garage(avoir.getGarage())
                .build());
    }

    public DocumentRetournableResponseDto construireRetournables(
            Facturation doc,
            String typeDocument,
            BigDecimal montantHT,
            BigDecimal montantTVA,
            BigDecimal montantTimbre,
            BigDecimal montantTTC,
            BigDecimal montantPaye,
            BigDecimal resteAPayer,
            Boolean tvaApplicable,
            BigDecimal tauxTvaEffectif,
            BigDecimal timbreFiscalRate,
            BigDecimal tauxRemiseClient,
            List<? extends Facturation> avoirsExistants) {

        Client client = resolveClient(doc);
        Vehicule vehicule = resolveVehicule(doc);
        Map<Long, Integer> dejaPieces = calculerQuantitesPiecesDejaRetournees(doc, avoirsExistants);
        Map<Long, Integer> dejaMo = calculerHeuresMoDejaRetournees(doc, avoirsExistants);

        List<DocumentRetournableResponseDto.LignePieceRetournableDto> pieces = new ArrayList<>();
        if (doc.getLignesFacturationPieces() != null) {
            for (LigneFacturationPiece lp : doc.getLignesFacturationPieces()) {
                PieceDetache p = lp.getPiece() != null ? (PieceDetache) Hibernate.unproxy(lp.getPiece()) : null;
                int qteFacturee = lp.getQuantite() != null ? lp.getQuantite() : 0;
                int deja = dejaPieces.getOrDefault(lp.getId(), 0);
                pieces.add(DocumentRetournableResponseDto.LignePieceRetournableDto.builder()
                        .ligneSourceId(lp.getId())
                        .pieceId(p != null ? p.getId() : null)
                        .designationPiece(p != null ? p.getDesignation() : lp.getDesignationPds())
                        .referencePiece(p != null ? p.getReference() : null)
                        .isCustom(Boolean.TRUE.equals(lp.getIsCustom()) || p == null)
                        .prixUnitaire(lp.getPrix())
                        .tauxRemise(nz(lp.getTauxRemise()))
                        .quantiteFacturee(qteFacturee)
                        .quantiteDejaRetournee(deja)
                        .quantiteRestante(Math.max(0, qteFacturee - deja))
                        .build());
            }
        }

        List<DocumentRetournableResponseDto.LigneMainDoeuvreRetournableDto> mos = new ArrayList<>();
        if (doc.getLignesFacturationMainDoeuvres() != null) {
            for (LigneFacturationMainDoeuvre lm : doc.getLignesFacturationMainDoeuvres()) {
                int hFacture = lm.getNbreHeure() != null ? lm.getNbreHeure() : 0;
                int deja = dejaMo.getOrDefault(lm.getId(), 0);
                String desc = lm.getMainDoeuvre() != null && lm.getMainDoeuvre().getCategorie() != null
                        ? lm.getMainDoeuvre().getCategorie().getNom()
                        : null;
                mos.add(DocumentRetournableResponseDto.LigneMainDoeuvreRetournableDto.builder()
                        .ligneSourceId(lm.getId())
                        .mainDoeuvreId(lm.getMainDoeuvre() != null ? lm.getMainDoeuvre().getId() : null)
                        .descriptionMainDoeuvre(desc)
                        .tarifHoraire(lm.getTarifHoraire())
                        .tauxRemise(nz(lm.getTauxRemise()))
                        .nbreHeureFacture(hFacture)
                        .nbreHeureDejaRetourne(deja)
                        .nbreHeureRestant(Math.max(0, hFacture - deja))
                        .build());
            }
        }

        return DocumentRetournableResponseDto.builder()
                .documentId(doc.getId())
                .numero(doc.getNumero())
                .typeDocument(typeDocument)
                .dateCreation(doc.getDateCreation())
                .clientId(client != null ? client.getId() : null)
                .clientNom(client != null ? ((client.getFirstName() != null ? client.getFirstName() : "")
                        + " " + (client.getLastName() != null ? client.getLastName() : "")).trim() : null)
                .vehiculeId(vehicule != null ? vehicule.getId() : null)
                .immatriculation(vehicule != null ? vehicule.getImmatriculation() : null)
                .marque(vehicule != null ? vehicule.getMarque() : null)
                .modele(vehicule != null ? vehicule.getModele() : null)
                .kilometrage(doc.getKilometrage())
                .montantHT(montantHT)
                .montantTVA(montantTVA)
                .montantTimbre(montantTimbre)
                .montantTTC(montantTTC)
                .montantTotal(doc.getMontantTotal())
                .montantPaye(montantPaye)
                .resteAPayer(resteAPayer)
                .tvaApplicable(tvaApplicable)
                .tauxTvaEffectif(tauxTvaEffectif)
                .timbreFiscalRate(timbreFiscalRate)
                .tauxRemiseClient(tauxRemiseClient)
                .lignesPieces(pieces)
                .lignesMainDoeuvres(mos)
                .build();
    }

    public void synchroniserRecuEnCours(Long clientId) {
        if (clientId == null) return;
        Recu recu = recuRepository.findFirstByClientIdAndDateFinIsNullOrderByIdDesc(clientId).orElse(null);
        if (recu == null) return;

        BigDecimal resteGlobal = BigDecimal.ZERO;
        for (Facture f : factureRepository.findFacturesImpayeesByClientId(clientId)) {
            resteGlobal = resteGlobal.add(DocumentRecuDto.from(f).resteAPayer());
        }
        for (NoteDePrix n : noteDePrixRepository.findNotesImpayeesByClientId(clientId)) {
            resteGlobal = resteGlobal.add(DocumentRecuDto.from(n).resteAPayer());
        }

        BigDecimal payeRecu = nz(recu.getMontantPaye());
        if (resteGlobal.signum() <= 0) {
            if (payeRecu.signum() <= 0) {
                recuRepository.delete(recu);
                return;
            }
            recu.setMontant(payeRecu);
            if (recu.avanceDisponible().signum() == 0) recu.setDateFin(LocalDateTime.now());
        } else {
            recu.setMontant(payeRecu.add(resteGlobal));
        }
        recuRepository.save(recu);
    }

    public BigDecimal montantNet(BigDecimal brut, BigDecimal tauxRemise) {
        if (brut == null) return BigDecimal.ZERO;
        BigDecimal remise = nz(tauxRemise);
        if (remise.signum() <= 0) return brut;
        return brut.multiply(BigDecimal.valueOf(100).subtract(remise))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    public BigDecimal nz(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }

    private LigneFacturationPiece resoudreLignePieceSource(Facturation doc, LigneFacturationPieceRequest req) {
        List<LigneFacturationPiece> sources = doc.getLignesFacturationPieces();
        if (sources == null || sources.isEmpty()) {
            throw new BadRequestException("Le document " + doc.getNumero() + " ne contient aucune pièce.");
        }
        Long targetLigneId = req.getLigneSourceId() != null ? req.getLigneSourceId() : req.getId();
        if (targetLigneId != null) {
            return sources.stream()
                    .filter(l -> targetLigneId.equals(l.getId()))
                    .findFirst()
                    .orElseThrow(() -> new BadRequestException(
                            "La ligne de pièce #" + targetLigneId + " n'appartient pas au document " + doc.getNumero() + "."));
        }
        if (req.getPieceId() != null) {
            List<LigneFacturationPiece> matches = sources.stream()
                    .filter(l -> l.getPiece() != null && req.getPieceId().equals(l.getPiece().getId()))
                    .toList();
            if (matches.isEmpty()) {
                throw new BadRequestException(
                        "La pièce #" + req.getPieceId() + " ne figure pas sur le document " + doc.getNumero() + ".");
            }
            if (matches.size() > 1) {
                throw new BadRequestException(
                        "Plusieurs lignes correspondent à la pièce #" + req.getPieceId() + " : précisez ligneSourceId.");
            }
            return matches.get(0);
        }
        throw new BadRequestException("Chaque ligne de pièce retournée doit préciser ligneSourceId (ou id / pieceId).");
    }

    private LigneFacturationMainDoeuvre resoudreLigneMoSource(Facturation doc, LigneFacturationMainDoeuvreRequest req) {
        List<LigneFacturationMainDoeuvre> sources = doc.getLignesFacturationMainDoeuvres();
        if (sources == null || sources.isEmpty()) {
            throw new BadRequestException("Le document " + doc.getNumero() + " ne contient aucune main-d'œuvre.");
        }
        Long targetLigneId = req.getLigneSourceId() != null ? req.getLigneSourceId() : req.getId();
        if (targetLigneId != null) {
            return sources.stream()
                    .filter(l -> targetLigneId.equals(l.getId()))
                    .findFirst()
                    .orElseThrow(() -> new BadRequestException(
                            "La ligne de main-d'œuvre #" + targetLigneId + " n'appartient pas au document " + doc.getNumero() + "."));
        }
        if (req.getMainDoeuvreId() != null) {
            List<LigneFacturationMainDoeuvre> matches = sources.stream()
                    .filter(l -> l.getMainDoeuvre() != null && req.getMainDoeuvreId().equals(l.getMainDoeuvre().getId()))
                    .toList();
            if (matches.isEmpty()) {
                throw new BadRequestException(
                        "La main-d'œuvre #" + req.getMainDoeuvreId() + " ne figure pas sur le document " + doc.getNumero() + ".");
            }
            if (matches.size() > 1) {
                throw new BadRequestException(
                        "Plusieurs lignes correspondent à la main-d'œuvre #" + req.getMainDoeuvreId() + " : précisez ligneSourceId.");
            }
            return matches.get(0);
        }
        throw new BadRequestException("Chaque ligne de main-d'œuvre retournée doit préciser ligneSourceId (ou id / mainDoeuvreId).");
    }

    private void appliquerEntreeStockRetour(
            PDP pdp,
            int quantite,
            String numAvoir,
            String typeDocMouvement,
            String numSource,
            Agent agent,
            Vehicule vehicule,
            sn.oas.facturation.features.garage.data.entity.Garage garage) {
        double magasinAvant = pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0;
        double atelierAvant = pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0;
        double qteReelleAvant = pdp.getQteReelle() != null ? pdp.getQteReelle() : (magasinAvant + atelierAvant);

        pdp.setStockMagasin(magasinAvant + quantite);
        pdp.setQteReelle(qteReelleAvant + quantite);
        pieceDetacheRepository.save(pdp);

        pieceMouvementRepository.save(PieceMouvement.builder()
                .type(TypeMouvement.ENTREE)
                .quantite((double) quantite)
                .stockMagasinAvant(magasinAvant)
                .stockAtelierAvant(atelierAvant)
                .stockMagasinApres(pdp.getStockMagasin())
                .stockAtelierApres(atelierAvant)
                .stockReelApres(pdp.getQteReelle())
                .prenom(agent != null ? agent.getFirstName() : "")
                .nom(agent != null ? agent.getLastName() : "")
                .numDocument(numAvoir)
                .typeDocument(typeDocMouvement)
                .numeroSerie(pdp.getReference())
                .immatriculation(vehicule != null ? vehicule.getImmatriculation() : "")
                .motif("Retour pièce " + typeDocMouvement + " " + numAvoir + " (doc source " + numSource + ")")
                .piece(pdp)
                .agent(agent)
                .garage(garage)
                .build());
    }
}
