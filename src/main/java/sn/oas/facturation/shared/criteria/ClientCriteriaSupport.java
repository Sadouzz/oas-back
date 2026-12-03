package sn.oas.facturation.shared.criteria;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import sn.oas.facturation.features.client.data.entity.Client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Outils Criteria pour filtrer sur les attributs d'un {@link Client}.
 * <p>
 * {@code Client} hérite de {@code User} (héritage JOINED) : les colonnes {@code first_name},
 * {@code last_name}, {@code matricule}, {@code phone} vivent dans la table parente. Lorsqu'on
 * les lit via des LEFT JOIN imbriqués (facture → ordre → véhicule → client), Hibernate 7
 * oublie parfois de joindre la table parente (« entrée manquante de la clause FROM »).
 * On passe donc par un sous-requête EXISTS dont la racine est {@code Client}, ce qui
 * garantit une jointure d'héritage correcte.
 */
public final class ClientCriteriaSupport {

    private ClientCriteriaSupport() {
    }

    /**
     * Vrai si l'un des clients joints satisfait le critère.
     *
     * @param clients jointures (éventuellement nulles côté LEFT JOIN) vers des {@link Client}
     * @param critere critère évalué sur la racine {@code Client} de la sous-requête
     */
    public static Predicate clientCorrespond(CriteriaQuery<?> query, CriteriaBuilder cb,
                                             List<? extends From<?, ?>> clients,
                                             Function<Root<Client>, Predicate> critere) {
        Subquery<Integer> sous = query.subquery(Integer.class);
        Root<Client> c = sous.from(Client.class);
        List<Predicate> liens = new ArrayList<>();
        for (From<?, ?> client : clients) {
            liens.add(cb.equal(c.get("id"), client.get("id")));
        }
        sous.select(cb.literal(1))
                .where(cb.or(liens.toArray(Predicate[]::new)), critere.apply(c));
        return cb.exists(sous);
    }

    /** Recherche textuelle (matricule, code, prénom, nom, nom complet, téléphone) sur un client. */
    public static Predicate rechercheTexte(CriteriaBuilder cb, Root<Client> c, String motif, boolean avecCodeEtTelephone) {
        String pattern = "%" + motif.toLowerCase() + "%";
        Expression<String> prenom = cb.coalesce(c.<String>get("firstName"), "");
        Expression<String> nom = cb.coalesce(c.<String>get("lastName"), "");
        List<Predicate> ou = new ArrayList<>();
        ou.add(cb.like(cb.lower(cb.coalesce(c.<String>get("matricule"), "")), pattern));
        ou.add(cb.like(cb.lower(prenom), pattern));
        ou.add(cb.like(cb.lower(nom), pattern));
        ou.add(cb.like(cb.lower(cb.concat(cb.concat(prenom, " "), nom)), pattern));
        if (avecCodeEtTelephone) {
            ou.add(cb.like(cb.lower(cb.coalesce(c.<String>get("codeClient"), "")), pattern));
            ou.add(cb.like(cb.lower(cb.coalesce(c.<String>get("phone"), "")), pattern));
            String chiffres = motif.replaceAll("[^0-9]", "");
            if (chiffres.length() >= 6) {
                ou.add(cb.like(telephoneChiffres(cb, c), "%" + chiffres + "%"));
            }
        }
        return cb.or(ou.toArray(Predicate[]::new));
    }

    /** Téléphone du client réduit à ses chiffres. */
    public static Expression<String> telephoneChiffres(CriteriaBuilder cb, Root<Client> c) {
        return cb.function("regexp_replace", String.class,
                cb.coalesce(c.<String>get("phone"), ""), cb.literal("[^0-9]"), cb.literal(""), cb.literal("g"));
    }

    /** coalesce(e1, e2, ..., '') : première valeur non nulle, chaîne vide sinon. */
    @SafeVarargs
    public static Expression<String> coalesceText(CriteriaBuilder cb, Expression<String>... expressions) {
        Expression<String> result = cb.coalesce(expressions[expressions.length - 1], "");
        for (int i = expressions.length - 2; i >= 0; i--) result = cb.coalesce(expressions[i], result);
        return result;
    }
}
