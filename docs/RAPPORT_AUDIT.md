# Rapport d'audit, corrections et stabilisation — PropTech (`PropTech33`)

- **Dépôt / dossier audité :** `C:\Users\XPRISTO\git\PropTech33` (dépôt `Alinysco/ProptechSimple`)
- **Branche de correction :** `fix/audit-stabilisation` (créée depuis `master` au commit `22eabc2`, **aucun push effectué**)
- **Dépôt original `C:\Users\XPRISTO\git\PropTech` :** intact (lecture seule, aucune modification)
- **Référence prioritaire :** *Les Projets à réaliser par les groupes de 2ITE – 2026/2027* (`Projets_J2EE_-_2026-2027.pdf`, **pages 13–14 : Projet 9 — PropTech** et **pages 19–20 : Exigences obligatoires & Socle technique commun**)
- **Contrainte respectée :** aucune nouvelle technologie/dépendance ajoutée à `pom.xml`

---

## 1. Problèmes réels trouvés et corrections effectuées

### P0 — Critiques

| ID | Problème constaté (prouvé dans le code / en base) | Fichier(s) | Correction effectuée |
| :--- | :--- | :--- | :--- |
| **P0-SEC-1** | **9 fichiers `bin/` suivis dans Git**, dont `bin/src/main/resources/application.properties` contenant **`spring.datasource.password=1234`** et `ddl-auto=update`. `.gitignore` n'excluait pas `/bin/`. | `.gitignore`, `bin/**` | Ajout de `/bin/` dans `.gitignore`, `git rm -r --cached bin`, et écrasement local de `bin/src/main/resources/application.properties` avec la version propre utilisant `${ORACLE_PASSWORD}`. **Voir alerte sécurité Git ci-dessous.** |
| **P0-SEC-2** | **Secret HMAC-SHA256 codé en dur par défaut** (`:dev-payment-callback-secret`) sur le webhook public `POST /api/integrations/paiements/callback`, permettant de forger des confirmations de paiement si la propriété est omise. | `PaymentCallbackSignatureService.java`, `application.properties`, `ApiControllersTest.java` | Suppression de la valeur par défaut en dur ; ajout de `app.payment.callback-secret=${PAYMENT_CALLBACK_SECRET:${OTP_SECRET}}` ; validation d'une longueur minimale de 16 caractères. |
| **P0-ASYNC-1** | **Bug d'auto-invocation Spring `@Transactional` dans `OutboxSyncWorker`** : `executerCycle()` (`@Scheduled`) appelait `this.traiterProchain()` (`@Transactional`) dans la même classe, contournant le proxy Spring. **Preuve en base réelle :** 3 événements `CONTRAT` étaient bloqués à `PENDING` (`tentatives = 0`) dans Oracle et MongoDB contenait `0` document. | `OutboxProcessorService.java` (nouveau), `OutboxSyncWorker.java`, `OutboxService.java`, `OutboxServiceAndWorkerTest.java` | Extraction du traitement unitaire `@Transactional` dans le service Spring `OutboxProcessorService`, appelé par `OutboxSyncWorker` via le proxy ; ajout explicite de `Propagation.MANDATORY` sur `OutboxService`. **Preuve après fix :** les 3 événements bloqués sont passés à **`DONE`** et sont projetés dans MongoDB (`evenements_activite`: 3 documents `CONTRAT_CREE`, `CONTRAT_VALIDE`, `CONTRAT_SIGNE`). |
| **P0-UI-1** | **Crash HTTP 500 sur `/incidents/{id}`** : `templates/incidents/detail.html` appelait `${incident.bienType()}`, absent du record `IncidentResponse`. | `IncidentResponse.java`, `IncidentService.java`, `MvcViewsTest.java` | Ajout du champ `String bienType` (avec constructeur de compatibilité à 9 arguments) alimenté par `incident.getBien().getType()` + test `@WebMvcTest` dédié. |

### P1 — Majeurs

| ID | Problème constaté | Fichier(s) | Correction effectuée |
| :--- | :--- | :--- | :--- |
| **P1-SEC-3** | **`POST /api/auth/login` retournait `500` au lieu de `401`** sur mauvais mot de passe car `ResponseStatusException` était capturée par `@ExceptionHandler(Exception.class)`. | `AuthController.java`, `GlobalApiExceptionHandler.java`, `ApiControllersTest.java` | Utilisation de `UnauthorizedException("Identifiants invalides.")` + handler explicite `ErrorResponseException` dans `GlobalApiExceptionHandler` (testé unitairement et en direct : HTTP `401`). |
| **P1-DB-1** | **Clé étrangère `fk_contrats_candidature` manquante** (commentaire oublié dans `V7`) et **aucune validation métier** de `Contrat.candidatureId`. | `V13__add_fk_contrats_candidature.sql` (nouveau), `ContratService.java`, `ContratServiceTest.java` | Nouvelle migration corrective `V13` (sans modifier `V1..V12`) vérifiée `ENABLED` sur Oracle + contrôle dans `ContratService.creer` (la candidature doit exister, être `ACCEPTEE`, et concerner le même `Bien`). |
| **P1-BIZ-1** | **Incohérence `F1 <-> F2 <-> F4`** : `AnnonceRepository` et `DisponibiliteService.estDisponible` ignoraient les contrats `SIGNE`/`ACTIF` lors du calcul de disponibilité et attendaient jusqu'à 60 s pour désactiver une annonce incompatible. | `AnnonceRepository.java`, `VersionContratRepository.java`, `DisponibiliteService.java`, `ContratService.java`, `ContratServiceTest.java` | Extension des requêtes JPQL (`INCOMPATIBLE`, `catalogue`, `compterIndisponibilites`, `countChevauchementsActifs`) aux contrats `SIGNE`/`ACTIF` + désactivation immédiate des annonces publiées incompatibles lors d'une indisponibilité, signature, activation ou avenant. |

### P2 — Modérés

| ID | Problème constaté | Fichier(s) | Correction effectuée |
| :--- | :--- | :--- | :--- |
| **P2-BIZ-2** | Le rôle `PROPRIETAIRE` recevait `403` sur `/incidents` et `/interventions`, contrairement aux exigences du sujet (consultation de ses biens, revenus et demandes d'intervention). | `IncidentRepository.java`, `InterventionRepository.java`, `IncidentService.java`, `InterventionService.java`, `IncidentController.java`, `InterventionController.java`, `fragments.html`, `incidents/detail.html`, `incidents/liste.html`, `interventions/detail.html`, `interventions/liste.html` | Ouverture **strictement en lecture seule** de `/incidents` et `/interventions` au `PROPRIETAIRE` (filtrées sur ses propres biens). Tous les formulaires `POST` restent réservés à `LOCATAIRE`, `GESTIONNAIRE` et `PRESTATAIRE`. |
| **P2-SEC-4** | `JwtConfig` ne vérifiait ni la longueur minimale de la clé (32 octets) ni la présence obligatoire de `exp` et `sub` ; `/actuator/health` redirigeait vers `/login` (`302`) ; `DocumentApiController` n'avait pas `@Min`/`@Max`. | `JwtConfig.java`, `SecurityConfig.java`, `DocumentApiController.java`, `SecurityAndOtpTest.java` | Validation clé ≥ 32 octets + validateur `sub`/`exp` obligatoires ; `GET /actuator/health/**` ouvert en `permitAll()` (`show-details=when_authorized` conservé) ; `@Min`/`@Max` ajoutés sur `DocumentApiController`. |
| **P2-TEST-1** | Absence de tests d'intégration Oracle réels pour `VisiteService` (`C2`) et pour le cycle `Outbox` Oracle → MongoDB. | `VisiteConcurrencyOracleTest.java`, `OutboxOracleMongoIntegrationTest.java` | Création et exécution réussie des deux tests `@Tag("external")` sur Docker Oracle & MongoDB. |
| **P2-DOC-1** | Documentation partiellement obsolète (`V7` au lieu de `V8`, anciens noms de classes Outbox), absence de diagrammes UML complets et de CI GitHub Actions. | `.github/workflows/build-test.yml`, `docs/DIAGRAMMES_UML.md`, `docs/UML_SEQUENCES_S1_S3.md`, `docs/PHOTOS_SIGNATURE.md`, `docs/MATRICE_CONFORMITE.md`, `docs/GUIDE_SOUTENANCE_4_MEMBRES.md`, `docs/GUIDE_EXECUTION_ET_TESTS.md`, `README.md` | Création / mise à jour complète et alignée sur le code réel. |

---

## 2. Alerte sécurité historique Git (sans réécriture d'historique)

Le fichier `bin/src/main/resources/application.properties` contenant `spring.datasource.password=1234` est présent dans le **commit initial `22eabc2`** de l'historique Git (et peut aussi exister dans le dépôt distant si ce commit a été poussé).

- **Action effectuée :** retiré de l'index Git (`git rm -r --cached bin`), ignoré via `/bin/` dans `.gitignore`, et écrasé localement sur le disque.
- **Recommandation :** **aucune réécriture d'historique ni force push n'ont été effectués**. Il est recommandé d'utiliser un autre mot de passe que `1234` en dehors du poste de développement local (et de ne jamais committer le dossier `bin/`).

---

## 3. Éléments non résolus / non ajoutés (volontairement, conformément au `NB`)

Les outils/technologies suivants ne sont **pas présents dans `pom.xml`** et n'ont **pas été ajoutés** afin de respecter la consigne (*« n'ajoutez pas une technologie qui n'est pas déjà dans le projet, mentionner le seulement »*) :

1. **Documentation OpenAPI / Swagger UI (`springdoc-openapi`) — point désormais résolu :** absente lors de cet audit initial, puis ajoutée à la demande de l'équipe. Voir [OPENAPI.md](OPENAPI.md) et `OpenApiDocumentationTest`. La restriction initiale d'ajout de dépendances a été levée pour cette fonctionnalité.
2. **Analyse statique Maven (Checkstyle / SpotBugs)** : présente dans l'ancien dépôt d'origine `PropTech`, absente dans `PropTech33`.
3. **Testcontainers** : les tests d'intégration réels s'exécutent actuellement contre les conteneurs Docker Compose (`oracle`, `mongodb`, `mailpit`).
4. **Dockerfile applicatif** : `docker-compose.yml` conteneurise les dépendances (`oracle`, `mongodb`, `mailpit`), mais Spring Boot est lancé depuis Eclipse / Maven selon la préférence de l'équipe.
5. **Options facultatives du sujet PropTech p. 14** (*« pourra intégrer / stocker »*) : stockage S3, moteur de recherche documentaire, signature électronique externe et collection MongoDB `bien_details`.

---

## 4. Résultats réels des tests exécutés (Java 21.0.11)

### A. Tests unitaires, MVC, API et sécurité (`-Dproptech.external-tests=false`)
- **Commande :** `.\mvnw.cmd -o test "-Dproptech.external-tests=false"`
- **Résultat :** **`Tests run: 33, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS`** (39,6 s)
  - `ApiControllersTest` (3/3) : callback `401` sans signature / `200` signé, contrat `200`/`404`/`409`, login mauvais mot de passe `401`
  - `MvcViewsTest` (3/3) : `/login`, `/register` (CSRF), `/contrats`, `/echeances`, `/reporting`, `/incidents/12` (`bienType` affiché pour `PROPRIETAIRE`, `403` pour `CANDIDAT`)
  - `PaymentSimulatorAndSignatureTest` (2/2) : HMAC-SHA256 et 5 scénarios simulateur
  - `SecurityAndOtpTest` (4/4) : inscription `CANDIDAT`, RBAC/anti-IDOR `UtilisateurCourant`, OTP HMAC-SHA256, `JwtConfig` + `JwtService` (signature, secret invalide, expiré, mauvais `issuer`, `exp` manquant, clé trop courte)
  - `AnnonceVisiteCandidatureServiceTest` (4/4), `BienServiceTest` (3/3), `ContratServiceTest` (6/6, incluant validation `candidatureId` et désactivation d'annonce incompatible), `MaintenanceAndReportingServiceTest` (3/3), `OutboxServiceAndWorkerTest` (2/2), `PaiementServiceTest` (3/3)

### B. Tests d'intégration et de concurrence réels (Docker Oracle XE 21 + MongoDB 7)
- **Commande :** `.\mvnw.cmd -o test "-Dtest=ContratConcurrencyOracleTest,PaiementConcurrencyOracleTest,VisiteConcurrencyOracleTest,OutboxOracleMongoIntegrationTest"`
- **Résultat :** **`Tests run: 5, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS`** (37,8 s)
  - `ContratConcurrencyOracleTest` (`C1`) : 1/1 PASS
  - `PaiementConcurrencyOracleTest` (`C3` & `S3`) : 2/2 PASS
  - `VisiteConcurrencyOracleTest` (`C2`) : 1/1 PASS
  - `OutboxOracleMongoIntegrationTest` (`Oracle -> MongoDB`) : 1/1 PASS

### C. Démarrage réel Spring Boot (port `8089`) et vérifications HTTP bout-en-bout
- **`GET /actuator/health` :** `200 {"groups":["liveness","readiness"],"status":"UP"}`
- **`POST /api/auth/login` (mauvais mot de passe) :** `401 Unauthorized`
- **`POST /api/auth/login` (6 rôles avec `Proptech123!`) :** `200 OK` pour `GESTIONNAIRE`, `PROPRIETAIRE`, `LOCATAIRE`, `AGENT`, `CANDIDAT`, `PRESTATAIRE` (`accessToken` Bearer, `expiresIn=3600`)
- **Contrôles RBAC API (17/17 conformes) :**
  - `GET /api/biens` : sans JWT `401`, JWT invalide `401`, `GESTIONNAIRE` `200`, `CANDIDAT` `403`, `LOCATAIRE` `403`
  - `GET /api/contrats` : `GESTIONNAIRE` `200`, `PROPRIETAIRE` `200`, `LOCATAIRE` `200`, `AGENT` `403`
  - `GET /api/annonces/catalogue` : `CANDIDAT` `200`, `AGENT` `200`, `LOCATAIRE` `403`
  - `GET /api/echeances` : `LOCATAIRE` `200`, `PRESTATAIRE` `403`
  - `GET /api/visites` (`CANDIDAT`) `200`, `GET /api/candidatures` (`AGENT`) `200`
  - `POST /api/integrations/paiements/callback` (sans signature) : `401`
- **Contrôles MVC session `PROPRIETAIRE` (8/8 conformes) :**
  - `200` sur `/dashboard`, `/patrimoine/biens`, `/contrats`, `/echeances`, `/incidents`, `/interventions`, `/reporting`
  - `403` sur `/incidents/nouveau` (réservé au locataire)
- **Vérification Oracle & MongoDB après démarrage réel :**
  - Flyway `V12` et `V13` (`add fk contrats candidature`) : `success = 1`
  - Contrainte Oracle `FK_CONTRATS_CANDIDATURE` : **`ENABLED`**
  - Table `outbox_events` : **`DONE = 3`** (les 3 événements `PENDING` historiques ont été automatiquement traités !)
  - MongoDB `evenements_activite` : **`3` documents** (`CONTRAT_CREE`, `CONTRAT_SIGNE`, `CONTRAT_VALIDE`)
