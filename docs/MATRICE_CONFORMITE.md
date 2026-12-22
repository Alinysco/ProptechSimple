# Matrice de conformité — PropTech (`PropTech33`)

> **Référence prioritaire :** cahier des charges **ORIGINAL** du professeur — *« Les Projets à réaliser par les groupes de 2ITE – 2026/2027 »* (`Projets_J2EE_-_2026-2027.pdf`) :
> - **Pages 13–14 :** *Projet 9 — PropTech : Gestion des biens immobiliers et des contrats de location*
> - **Pages 19–20 :** *Exigences obligatoires pour chaque équipe*, *Socle technique commun aux 12 projets* et *Contraintes techniques imposées*
>
> **Important :** les éléments marqués *« pourra »* dans le sujet sont **facultatifs** ; les ajouts issus uniquement du *Cahier des charges V3* de l'équipe sont explicitement distingués des obligations du professeur. Conformément à la consigne, **aucune nouvelle technologie/dépendance** n'a été ajoutée à `pom.xml` : les outils absents sont uniquement mentionnés.

---

## 1. Exigences fonctionnelles — Projet 9 : PropTech (p. 13–14)

| Exigence du professeur | Nature | Module | Fichiers réalisant l'exigence | État final | Problème constaté à l'audit | Correction effectuée |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **F1** — Gérer biens, caractéristiques, propriétaires, documents, historiques de disponibilité, équipements et interventions | Obligatoire | F1 | `Bien`, `Equipement`, `Disponibilite`, `Document`, `AffectationAgentBien`, `BienService`, `EquipementService`, `DisponibiliteService`, `DocumentService`, `AffectationAgentBienService`, `BienApiController`, `BienMvcController`, `templates/patrimoine/**` | Conforme | `estDisponible` ignorait les contrats `SIGNE`/`ACTIF` ; absence de validation `@Min`/`@Max` sur `DocumentApiController` | Prise en compte des contrats bloquants dans `DisponibiliteService.estDisponible` et validation `@Min`/`@Max` ajoutée |
| **F2** — Publication des annonces (loyer, charges, conditions, caractéristiques, disponibilité), filtres (ville, type, budget, autres), désactivation si non conforme à la disponibilité réelle | Obligatoire | F2 | `Annonce`, `PhotoAnnonce`, `AnnonceRepository`, `AnnonceService`, `PhotoAnnonceService`, `AnnonceApiController`, `AnnonceController`, `templates/annonces/**` | Conforme | `AnnonceRepository.INCOMPATIBLE` et `compterIndisponibilites` ignoraient les baux `SIGNE`/`ACTIF` ; désactivation différée de 60 s | Extension des requêtes JPQL aux contrats `SIGNE`/`ACTIF` + désactivation immédiate à la création d'indisponibilité, signature, activation et avenant |
| **F3** — Demandes de visites, disponibilités agent, prévention des conflits, résultats des visites ; dossiers de candidature avec statut clair et accès restreint | Obligatoire | F3 | `CreneauAgent`, `Visite`, `Candidature`, `CreneauAgentService`, `VisiteService`, `CandidatureService`, `PieceCandidatureService`, `VisiteApiController`, `VisiteController`, `CandidatureApiController`, `CandidatureController` | Conforme | Aucun test d'intégration Oracle réel pour la concurrence `C2` sur `VisiteService` | Ajout de `VisiteConcurrencyOracleTest` (`@Tag("external")`) vérifiant le verrouillage `Bien -> Agent` |
| **F4** — Préparer contrats, dates, échéances, loyer, charges, validations et signatures ; empêcher chevauchements incompatibles ; opérations versionnées et auditées | Obligatoire | F4 | `Contrat`, `VersionContrat`, `JournalAudit`, `ContratService`, `ContratApiController`, `ContratMvcController`, `V7__create_contrats_finances_schema.sql`, `V13__add_fk_contrats_candidature.sql` | Conforme | Pas de FK SQL `fk_contrats_candidature` ni de contrôle métier `ACCEPTEE` / même bien sur `candidatureId` | Migration corrective `V13__add_fk_contrats_candidature.sql` + contrôle métier dans `ContratService.creer` + désactivation immédiate d'annonce incompatible |
| **F5** — Générer échéances prévues, enregistrer paiements déclarés ou confirmés par prestataire, signaler retards ; ne jamais assimiler une échéance à un paiement reçu | Obligatoire | F5 | `Echeance`, `Paiement`, `PaiementService`, `PaymentCallbackController`, `PaymentCallbackSignatureService`, `SimulatedPaymentGatewayClient`, `EcheanceApiController`, `EcheanceMvcController` | Conforme | Secret HMAC par défaut `"dev-payment-callback-secret"` dans le code | Externalisation obligatoire via `app.payment.callback-secret=${PAYMENT_CALLBACK_SECRET:${OTP_SECRET}}` + longueur minimale 16 car. |
| **F6** — Locataire signale incident (catégorie, priorité) ; gestionnaire affecte prestataire, suit intervention, enregistre coûts et clôture ; modification d'intervention clôturée uniquement par correction tracée | Obligatoire | F6 | `Incident`, `Intervention`, `CorrectionIntervention`, `RapportTechnique`, `IncidentService`, `InterventionService`, `RapportTechniqueService`, `IncidentController`, `InterventionController`, `templates/incidents/**`, `templates/interventions/**` | Conforme | Crash HTTP 500 sur `/incidents/{id}` (`incident.bienType()` manquant) ; `PROPRIETAIRE` bloqué en lecture sur ses biens | Ajout de `bienType` dans `IncidentResponse` & `IncidentService` ; accès lecture seule ajouté pour `PROPRIETAIRE` sur ses propres biens |
| **F7** — Propriétaires visualisent loyers, périodes de vacance et interventions de leurs biens ; gestionnaires disposent d'indicateurs consolidés selon leurs droits | Obligatoire | F7 | `ReportingService`, `ReportingController`, `IndicateursResponse`, `templates/reporting/dashboard.html`, requêtes `@Query` dans `Bien/Echeance/Paiement/VersionContrat/InterventionRepository` | Conforme | Le rôle `PROPRIETAIRE` ne pouvait pas ouvrir le détail des incidents/interventions depuis le menu | Ouverture en lecture seule de `/incidents` et `/interventions` au `PROPRIETAIRE` (filtrées strictement sur ses biens) |

---

## 2. Règles de gestion — Projet 9 (p. 14)

| Règle de gestion | Nature | État final | Mécanisme de garantie |
| :--- | :--- | :--- | :--- |
| Pas deux contrats actifs incompatibles sur la même période | Obligatoire | Conforme | Verrou `PESSIMISTIC_WRITE` sur `Bien` puis `Contrat` (`C1`) + `ContratService.verifierAbsenceChevauchement` + `ContratConcurrencyOracleTest` |
| Paiement associé à une échéance identifiable | Obligatoire | Conforme | FK `fk_paiements_echeance` NOT NULL + verrou `C3` sur `Echeance` + contrôle du solde restant |
| Intervention clôturée modifiable uniquement par opération corrective tracée | Obligatoire | Conforme | `InterventionService.avancer` refuse `CLOTUREE` ; `InterventionService.corriger` exige un `motif`, enregistre `CorrectionIntervention` (avant/après/auteur/date) et publie une nouvelle version MongoDB |
| Documents contractuels/privés protégés selon autorisations | Obligatoire | Conforme | Stockage hors répertoire web (`./uploads/documents`), noms UUID, validation des droits dans `DocumentService`, `PieceCandidatureService`, `PhotoAnnonceService`, en-tête `Cache-Control: no-store` |
| Modification d'un contrat ne doit pas effacer les versions précédentes | Obligatoire | Conforme | `VersionContrat` (numéro unique par contrat) : l'ancienne version passe à `REMPLACEE`, la nouvelle est créée en `VALIDEE` (`uk_versions_contrat_numero`) |

---

## 3. Architecture spécifique PropTech & options facultatives (p. 14)

| Élément | Nature | État final | Remarque |
| :--- | :--- | :--- | :--- |
| Oracle pour biens, contrats, échéances, visites et interventions | Obligatoire | Conforme | 23 tables métier + `flyway_schema_history`, migrations `V1..V13`, `ddl-auto=validate` |
| MongoDB pour rapports techniques et événements d'activité | Obligatoire / *« pourra »* | Conforme (corrigé) | Collections `rapports_techniques` et `evenements_activite` ; panne d'auto-invocation `@Transactional` corrigée via `OutboxProcessorService` |
| MongoDB `bien_details` (descriptions flexibles des biens) | Facultatif (*« pourra stocker »*) | Non implémenté (justifié) | Non exigé obligatoirement par le sujet ; Oracle couvre déjà les caractéristiques des biens (`adresse`, `ville`, `type`, `surface`, `equipements`). Mentionné sans ajout inutile |
| Stockage compatible S3 | Facultatif (*« pourra intégrer »*) | Non implémenté (stockage local privé) | Non ajouté conformément à la consigne de ne pas ajouter de nouvelle technologie |
| Moteur de recherche documentaire | Facultatif (*« pourra intégrer »*) | Non implémenté | Non ajouté conformément à la consigne |
| Signature électronique externe | Facultatif (*« pourra intégrer »*) | Remplacé par validation OTP interne | Le sujet autorise un environnement de test ; l'activation de contrat utilise un OTP email haché en HMAC-SHA256 |

---

## 4. Exigences obligatoires & socle technique commun (p. 19–20)

| Exigence | Nature | État final | Réalisation / Problème / Remarque |
| :--- | :--- | :--- | :--- |
| **Modélisation métier** (cas d'utilisation, classes, séquences) | Obligatoire | Conforme | Complété dans [DIAGRAMMES_UML.md](DIAGRAMMES_UML.md) et [UML_SEQUENCES_S1_S3.md](UML_SEQUENCES_S1_S3.md) |
| **Persistance Oracle + MongoDB + Flyway** | Obligatoire | Conforme | Oracle XE 21 + Flyway `V1..V13` (FK `fk_contrats_candidature` ajoutée en `V13`) + MongoDB 7 via Outbox |
| **Architecture** (Java 21, Spring Boot, Maven, MVC en couches, DTO, validation, exceptions centralisées) | Obligatoire | Conforme | Spring Boot 4.2.0, Java 21, séparation `controller` / `service` / `repository` / `dto` / `entity`, `GlobalApiExceptionHandler` + `GlobalMvcExceptionHandler` (`ErrorResponseException` corrigée) |
| **Sécurité & RBAC** (6 rôles, anti-IDOR, BCrypt, protection des routes) | Obligatoire | Conforme | `SecurityConfig` double chaîne (JWT API + Session/OIDC MVC), `UtilisateurCourant` vérifie base Oracle et rôle à chaque opération ; `bin/` retiré de Git (`password=1234` supprimé) |
| **Identité — JWT** (signature, `exp`, `iss`, `sub`, protection API) | Obligatoire | Conforme | `JwtConfig` durci (clé ≥ 32 octets, `iss`, `exp`, `sub` obligatoires). Note : le claim `aud` est une proposition de la doc V3 non exigée par le sujet original |
| **Identité — OAuth 2.0 / OIDC** | Obligatoire | Conforme | Google OIDC réel (`CustomOidcUserService` + `IdentiteExterneService`), pas de fusion auto avec compte local existant |
| **Identité — OTP** (côté serveur, non stocké en clair, expiration, tentatives, usage unique) | Obligatoire | Conforme | `OtpService` : code 6 chiffres `SecureRandom`, hash HMAC-SHA256 lié au `challengeId`, expiration 5 min, max 5 tentatives (`noRollbackFor = OtpException.class`), usage unique, délai de renvoi 60 s |
| **Workflow** (états, transitions contrôlées, historique) | Obligatoire | Conforme | Contrats (`BROUILLON -> VALIDE -> SIGNE -> ACTIF -> TERMINE/RESILIE/ANNULE`), Visites, Candidatures, Incidents, Interventions, Paiements |
| **Concurrence** (≥ 2 scénarios + tests) | Obligatoire | Conforme | **3 scénarios** verrouillés (`C1` Contrat, `C2` Visite, `C3` Paiement) + 3 tests Oracle réels (`ContratConcurrencyOracleTest`, `VisiteConcurrencyOracleTest`, `PaiementConcurrencyOracleTest`) |
| **Traitements asynchrones** (reprise, idempotence, gestion des échecs) | Obligatoire | Conforme (corrigé) | Pattern Outbox (`OutboxService` + `OutboxSyncWorker` + `OutboxProcessorService`), bail `PROCESSING`, reprise `30s * n`, `FAILED` après 5 échecs, relance manuelle F6, test d'intégration réel `OutboxOracleMongoIntegrationTest` |
| **Intégration externe / simulateur** | Obligatoire | Conforme | `SimulatedPaymentGatewayClient` (5 scénarios) + webhook HMAC-SHA256 + Mailpit SMTP |
| **Tests** (unitaires, intégration, sécurité, concurrence) | Obligatoire | Conforme | JUnit 5, Mockito, MockMvc, `@WebMvcTest`, `@SpringBootTest` sur Oracle & MongoDB réels (Testcontainers mentionné mais **non ajouté** pour ne pas introduire de nouvelle dépendance) |
| **Exploitation — Docker & Config externalisée** | Obligatoire | Partiellement conforme | `docker-compose.yml` fournit Oracle, MongoDB et Mailpit avec volumes persistants et healthchecks ; variables d'environnement OS utilisées ; `/actuator/health` ouvert en `permitAll()`. **Non ajouté :** `Dockerfile` applicatif (l'équipe lance Spring Boot via Eclipse/Maven) |
| **Exploitation — Logs et métriques** | Obligatoire | Présents | Logs SLF4J + Actuator (`health`, `info`, `metrics`) ; validation opérationnelle inchangée par l'ajout d'OpenAPI |
| **Documentation OpenAPI / Swagger UI** | Obligatoire | Conforme (ajouté et testé) | springdoc 3.3.0, API REST uniquement, JWT + signature callback, descriptions françaises, JSON/YAML, fichiers multipart/binaires ; `OpenApiDocumentationTest` et [guide OpenAPI](OPENAPI.md) |
| **Qualité — Pipeline CI** | Obligatoire | Conforme | Workflow GitHub Actions créé dans `.github/workflows/build-test.yml` (Java 21, tests rapides) |
| **Qualité — Analyse statique (Checkstyle/SpotBugs)** | Obligatoire | Non ajouté (mentionné) | Non présent dans `pom.xml` simplifié ; volontairement **non ajouté** conformément à la consigne (*« n'ajoutez pas une technologie qui n'est pas déjà dans le projet, mentionner le seulement »*) |
| **Documentation technique & guide d'installation** | Obligatoire | Conforme | `README.md`, `docs/RAPPORT_AUDIT.md`, `docs/MATRICE_CONFORMITE.md`, `docs/GUIDE_SOUTENANCE_4_MEMBRES.md`, `docs/GUIDE_EXECUTION_ET_TESTS.md` |
