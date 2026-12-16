Auteur : Codex | Date : 2026-12-10 | Action : consigner l’audit et les mises à niveau ciblées

# Audit des dépendances

## Dépendances backend signalées

L’audit initial du 4 décembre signalait `jose4j 0.7.9`, `bcprov-jdk15on 1.70` et demandait de vérifier la chaîne `web-push`.

| Composant | Avant | Après | Décision |
| --- | --- | --- | --- |
| `org.bitbucket.b_c:jose4j` | 0.7.9 direct et demandé aussi par `web-push 5.1.2` | 0.9.7 direct | Mise à niveau vers une version corrigée; la dépendance directe fixe la version résolue dans Maven. |
| Bouncy Castle | `bcprov-jdk15on 1.70` | `bcprov-jdk18on 1.87` | Remplacement par l’artefact Java 8+ maintenu, compatible avec Java 21. |
| `nl.martijndwars:web-push` | 5.1.2 | 5.1.2 | Version retenue; le projet publie toujours 5.1.2. Ses dépendances cryptographiques sont résolues par le POM racine. |

Le graphe Maven vérifié après mise à niveau résout `web-push 5.1.2`, `jose4j 0.9.7` et `bcprov-jdk18on 1.87`; l’ancien artefact `bcprov-jdk15on` n’est pas dans le graphe résolu. L’API Bouncy Castle est utilisée indirectement par Web Push. `CVE-2023-33201` concerne l’usage d’un LDAP CertStore pour valider des certificats; le projet met quand même à niveau la bibliothèque vulnérable, sans compter sur l’absence de ce chemin d’exécution.

## Dépendances frontend

Les versions Angular ont été alignées sur la génération 22.3, et le lockfile a été régénéré. `zod`, `postcss` et `source-map-js` ont aussi été mis à jour par des correctifs compatibles. `npm audit fix --omit=dev` a ramené l’audit de production à zéro vulnérabilité, sans option `--force`.

Le scan complet `npm audit` conserve six vulnérabilités modérées dans l’arbre de développement, issues de `glob` et de son usage par Karma / Rimraf. npm ne propose pas de correctif compatible (`npm audit fix` laisse ces six avis; seul `--force` suggère un downgrade majeur d’Angular Build). Ces outils servent au build et aux tests; le conteneur final copie les fichiers Angular générés vers Nginx et ne contient pas les outils Node du build.

## Vérifications

- Graphe ciblé: `./mvnw -Dmaven.repo.local=/tmp/oas-m2-repository -Dincludes=org.bitbucket.b_c:jose4j,org.bouncycastle:bcprov-jdk18on,org.bouncycastle:bcprov-jdk15on,nl.martijndwars:web-push dependency:tree`.
- Backend: `./mvnw -Dmaven.repo.local=/tmp/oas-m2-repository -DskipTests package` réussi; `PushServiceTest` réussi (2 tests).
- Frontend: `npm ci --ignore-scripts`, `npm run build` réussis; `npm audit --omit=dev` rapporte zéro vulnérabilité. Le scan complet garde 6 vulnérabilités modérées limitées au build/test.
- La compilation Angular avertit encore que `RouterLink` est inutilisé dans `NotesPrixComponent` et que le bundle initial dépasse le budget de 63,41 kB; ces éléments ne viennent pas de l’audit de dépendances.

## Sources consultées

- [Maven Central — jose4j 0.9.7](https://central.sonatype.com/artifact/org.bitbucket.b_c/jose4j).
- [Bouncy Castle Java](https://github.com/bcgit/bc-java) et [CVE-2023-33201](https://nvd.nist.gov/vuln/detail/CVE-2023-33201).
- [OWASP Dependency-Check](https://owasp.org/projects/Dependency-Check).
