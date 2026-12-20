# Guide pédagogique pour les 4 membres — Soutenance PropTech

Ce guide aide les quatre étudiants à comprendre et défendre **simplement et précisément** chaque module de **PropTech** (`PropTech33`) devant le professeur.

## Répartition recommandée des 4 membres

| Membre | Périmètre | Modules / thèmes clés |
| :--- | :--- | :--- |
| **Membre 1** | Sécurité, Identité & **F1 Patrimoine** | Spring Security (Session + JWT + OIDC Google), `UtilisateurCourant`, biens, équipements, indisponibilités, documents privés, affectations, archivage logique |
| **Membre 2** | **F2 Annonces** & **F3 Visites / Candidatures** | Brouillons, photos, publication, catalogue filtré, cohérence avec les contrats, Smart Calendar agent, visites (`C2`), pipeline de candidatures + justificatifs PDF |
| **Membre 3** | **F4 Contrats & OTP** & **F5 Échéances / Paiements** | Cycle de vie contrat, verrouillage `C1`, validation atomique OTP email, avenants versionnés, journal d'audit, échéances, paiements (`C3`), simulateur HMAC-SHA256 (`S3`) |
| **Membre 4** | **F6 Maintenance**, **Outbox / MongoDB** & **F7 Reporting** | Incidents, interventions, correction tracée, pattern Transactional Outbox (`OutboxService` + `OutboxSyncWorker` + `OutboxProcessorService`), MongoDB (`rapports_techniques`, `evenements_activite`), indicateurs F7 |

---

## Module 0 — Sécurité, Authentification & Identité (Membre 1)

- **Rôle :** authentifier les 6 rôles (`PROPRIETAIRE`, `LOCATAIRE`, `AGENT`, `GESTIONNAIRE`, `PRESTATAIRE`, `CANDIDAT`), sécuriser les pages web MVC (session + CSRF) et l'API REST `/api/**` (JWT stateless), et déléguer l'authentification externe via Google OpenID Connect.
- **Entités Oracle :** `Role`, `Utilisateur`, `IdentiteExterne`, `ChallengeOtp`.
- **Repositories :** `RoleRepository`, `UtilisateurRepository`, `IdentiteExterneRepository`, `ChallengeOtpRepository`.
- **Services / Composants :** `AuthService`, `UtilisateurService`, `IdentiteExterneService`, `OtpService`, `EmailService`, `JwtService`, `CustomUserDetailsService`, `CustomOidcUserService`, `UtilisateurCourant`.
- **Config :** `SecurityConfig` (2 chaînes : `@Order(1)` API JWT, `@Order(2)` MVC Session/OIDC + `/actuator/health` public), `JwtConfig`, `PasswordConfig` (BCrypt).
- **Contrôleurs :** `AuthController` (`POST /api/auth/login`), `AuthMvcController` (`/login`, `/register`, `/access-denied`).
- **Vues Thymeleaf :** `auth/login.html`, `auth/register.html`.
- **Méthodes clés :**
  - `JwtConfig.jwtSecretKey()` / `jwtDecoder(...)` : vérifie clé ≥ 32 octets, signature HS256, `issuer`, `exp` et `sub`.
  - `UtilisateurCourant.get()` : recharge systématiquement l'utilisateur actif depuis Oracle (y compris via `IdentiteExterne` pour Google OIDC) et bloque un compte désactivé.
  - `IdentiteExterneService.authenticate(...)` : crée un compte `CANDIDAT` pour un nouvel utilisateur Google vérifié, mais **refuse la fusion automatique** avec un compte local existant.
- **Parcours complet (`POST /api/auth/login`) :** `AuthController` → `AuthService.login` → `AuthenticationManager` + `CustomUserDetailsService` + `BCrypt` → `JwtService.generateToken` (ou `UnauthorizedException` → HTTP `401`).
- **Questions probables du professeur :**
  1. *Quelle est la différence entre OAuth 2.0 et OpenID Connect ?* → OAuth 2.0 sert à déléguer une autorisation d'accès ; OpenID Connect (OIDC) ajoute la couche d'authentification (`id_token`, `sub`, `email_verified`) qui permet à Google de prouver l'identité de l'utilisateur à PropTech.
  2. *Pourquoi avez-vous deux `SecurityFilterChain` ?* → Les API `/api/**` sont stateless (JWT dans `Authorization: Bearer`, sans session ni CSRF), alors que les pages Thymeleaf utilisent une session HTTP classique avec protection CSRF et redirection vers `/login`.
  3. *Comment empêchez-vous un utilisateur de modifier l'ID dans l'URL (IDOR) ?* → Chaque service vérifie le rôle et le périmètre réel en base Oracle (via `UtilisateurCourant` ou requêtes filtrées par `proprietaireId` / `locataireId` / `agentId` / `prestataireId`).
  4. *Où sont stockés les mots de passe ?* → Hachés avec BCrypt (`password_hash`) ; jamais en clair. Les secrets (`ORACLE_PASSWORD`, `JWT_SECRET`, `OTP_SECRET`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `PAYMENT_CALLBACK_SECRET`) viennent des variables d'environnement système.

---

## Module F1 — Gestion du patrimoine immobilier (Membre 1)

- **Rôle :** gérer le référentiel des biens, leurs équipements, les périodes d'indisponibilité, les documents privés, les affectations agent/bien et l'archivage logique sans perte d'historique.
- **Entités Oracle :** `Bien`, `Equipement`, `Disponibilite`, `Document` (`contexte = BIEN`), `AffectationAgentBien`.
- **Repositories :** `BienRepository`, `EquipementRepository`, `DisponibiliteRepository`, `DocumentRepository`, `AffectationAgentBienRepository`.
- **Services :** `BienService`, `EquipementService`, `DisponibiliteService`, `DocumentService`, `AffectationAgentBienService`, `LocalFileStorageService`, `PatrimoineLectureService`.
- **Contrôleurs :** `BienApiController`, `EquipementApiController`, `DisponibiliteApiController`, `DocumentApiController`, `AffectationAgentBienApiController` + équivalents MVC (`BienMvcController`, etc.).
- **Vues Thymeleaf :** `templates/patrimoine/**` (`biens`, `equipements`, `disponibilites`, `documents`, `affectations`).
- **Méthodes clés :**
  - `BienService.archiver(Long id)` : verrouille le bien et vérifie directement 6 repositories (aucune annonce publiée, visite en cours, candidature à l'étude, contrat signé/actif, incident non clôturé ou intervention non terminée) avant de passer `actif = false`.
  - `DisponibiliteService.estDisponible(...)` : vérifie les périodes bloquantes **ET** les contrats `SIGNE`/`ACTIF`. À l'ajout/modification d'une indisponibilité bloquante, les annonces publiées incompatibles sont désactivées immédiatement.
  - `LocalFileStorageService.store(...)` : contrôle la taille (10 Mo), les caractères interdits dans le nom, les *magic bytes* (PDF/JPEG/PNG) et stocke sous un nom UUID hors dossier public.
- **Relations :** F2 lit les biens et indisponibilités ; F4 verrouille `Bien` (`C1`) avant signature/activation ; F6 rattache les `Incident` au `Bien` ; F7 calcule le reporting sur les biens actifs.
- **Questions probables du professeur :**
  1. *Pourquoi archiver (`actif = false`) au lieu de `DELETE` ?* → Pour préserver l'intégrité référentielle et l'historique (contrats, paiements, interventions, documents) exigé par le cahier des charges.
  2. *Comment sécurisez-vous l'upload de fichiers ?* → Nom UUID, stockage hors `static/`, vérification des *magic bytes* (et pas juste de l'extension), plafond de taille, `Content-Disposition: attachment`, `X-Content-Type-Options: nosniff` et `Cache-Control: no-store`.

---

## Module F2 — Publication des annonces immobilières (Membre 2)

- **Rôle :** permettre aux agents affectés à un bien de créer des brouillons, ajouter une galerie photo, publier des offres filtrables dans un catalogue, et désactiver automatiquement les annonces incompatibles avec la disponibilité réelle.
- **Entités Oracle :** `Annonce`, `PhotoAnnonce`, `Document`.
- **Repositories :** `AnnonceRepository`, `PhotoAnnonceRepository`.
- **Services :** `AnnonceService`, `PhotoAnnonceService`.
- **Contrôleurs :** `AnnonceApiController`, `AnnonceController` (`/annonces/**`).
- **Vues Thymeleaf :** `annonces/mes-brouillons.html`, `annonces/formulaire.html`, `annonces/details.html`, `annonces/catalogue.html`, `annonces/photo.html`.
- **Méthodes clés :**
  - `AnnonceService.publier(id)` : verrouille l'annonce puis le bien, vérifie l'affectation active, la complétude (6 critères), l'absence d'indisponibilité **et de contrat `SIGNE`/`ACTIF`**, puis l'unicité de publication.
  - `AnnonceRepository.INCOMPATIBLE` : requête JPQL unique qui détecte un bien archivé, une indisponibilité bloquante **ou** un bail `SIGNE`/`ACTIF` couvrant `dateDisponibilite`.
  - `AnnonceService.verifierDisponibilitesAnnonces()` (`@Scheduled` toutes les 60 s) : filet de sécurité qui désactive toute annonce devenue incompatible (en complément de la désactivation immédiate dans F1 et F4).
- **Relations :** dépend de F1 (`Bien`, `AffectationAgentBien`, `Disponibilite`) et de F4 (`VersionContrat`) ; alimente F3 (`Visite`, `Candidature`).
- **Questions probables du professeur :**
  1. *Comment garantissez-vous qu'une annonce n'est plus visible si le bien est loué ou bloqué ?* → Double garantie : désactivation immédiate lors de la signature/activation d'un contrat (F4) ou de l'ajout d'une indisponibilité (F1), plus filtre JPQL dynamique dans le catalogue et tâche planifiée `@Scheduled` de veille.
  2. *À quoi sert `DEFERRABLE INITIALLY DEFERRED` dans `V8__photos_annonces.sql` ?* → Cela permet de réordonner les rangs (`0..9`) des photos dans une même transaction sans erreur temporaire d'unicité avant le `COMMIT`.

---

## Module F3 — Visites et candidatures (Membre 2)

- **Rôle :** gérer les créneaux de disponibilité des agents, les demandes/confirmations de visites sans conflit (`C2`), et les dossiers de candidature avec justificatifs PDF privés.
- **Entités Oracle :** `CreneauAgent`, `Visite`, `Candidature`, `Document` (`contexte = CANDIDATURE`).
- **Repositories :** `CreneauAgentRepository`, `VisiteRepository`, `CandidatureRepository`.
- **Services :** `CreneauAgentService`, `VisiteService`, `CandidatureService`, `PieceCandidatureService`.
- **Contrôleurs :** `CreneauAgentApiController`, `CreneauAgentController`, `VisiteApiController`, `VisiteController`, `CandidatureApiController`, `CandidatureController`.
- **Vues Thymeleaf :** `creneaux/liste.html`, `visites/**`, `candidatures/pipeline.html`, `candidatures/detail.html`.
- **Méthodes clés :**
  - `VisiteService.verrouillerBienEtAgent(...)` : règle **`C2`**, verrouille toujours dans l'ordre constant **`Bien` puis `Agent`** (`SELECT ... FOR UPDATE`) pour éviter tout *deadlock* et empêcher deux visites confirmées qui se chevauchent.
  - `VisiteService.disponibilites(...)` : soustrait dynamiquement les visites `CONFIRMEE` des créneaux de l'agent.
  - `CandidatureService.decider(...)` : impose le workflow strict `SOUMISE -> EN_ETUDE -> ACCEPTEE | REFUSEE` et trace l'historique daté.
- **Relations :** dépend de F2 (`Annonce`) ; publie `VISITE.*` et `CANDIDATURE.*` dans `OutboxService` (MongoDB `evenements_activite`) ; alimente F4 via `Contrat.candidatureId` (`fk_contrats_candidature`).
- **Questions probables du professeur :**
  1. *Comment évitez-vous qu'un agent ait deux visites simultanées en cas de clics concurrents ?* → Par verrouillage pessimiste Oracle (`PESSIMISTIC_WRITE`) dans l'ordre constant `Bien` → `Agent` (testé en multithread réel dans `VisiteConcurrencyOracleTest`).
  2. *Pourquoi verrouiller dans un ordre constant ?* → Pour éviter les interblocages (*deadlocks*) si deux transactions demandent les mêmes deux ressources dans l'ordre inverse.

---

## Module F4 — Contrats de location & OTP (Membre 3)

- **Rôle :** gérer le cycle de vie complet d'un bail (`BROUILLON -> VALIDE -> SIGNE -> ACTIF -> TERMINE / RESILIE` ou `ANNULE`), empêcher les chevauchements (`C1`), valider l'activation par OTP, versionner les avenants et auditer chaque opération.
- **Entités Oracle :** `Contrat`, `VersionContrat`, `JournalAudit`, `ChallengeOtp`.
- **Repositories :** `ContratRepository`, `VersionContratRepository`, `JournalAuditRepository`.
- **Services :** `ContratService`, `OtpService`, `EmailService`.
- **Contrôleurs :** `ContratApiController`, `ContratMvcController`.
- **Vues Thymeleaf :** `contrats/liste.html`, `contrats/formulaire.html`, `contrats/detail.html`.
- **Méthodes clés :**
  - `ContratService.creer(...)` : vérifie la référence unique, l'unicité et la validité métier de `candidatureId` (doit exister, être `ACCEPTEE`, et concerner le même `Bien`), crée la version 1 et écrit dans `journaux_audit` et `outbox_events`.
  - `ContratService.signer(...)` et `activer(...)` : règle **`C1`** (`Bien` verrouillé avant `Contrat`), contrôle de chevauchement, désactivation immédiate des annonces incompatibles.
  - `ContratService.activer(...)` : annotée `@Transactional(noRollbackFor = OtpException.class)` ! Si le code OTP est faux, le contrat reste `SIGNE`, **mais** l'incrément `tentatives` du challenge OTP est bien persisté (anti-bruteforce).
  - `ContratService.creerAvenant(...)` : passe l'ancienne version à `REMPLACEE` et crée une version `n+1` `VALIDEE` (historique préservé), puis ajuste uniquement les échéances futures non réglées.
- **Questions probables du professeur :**
  1. *Pourquoi `@Transactional(noRollbackFor = OtpException.class)` ?* → Si une transaction annulait tout sur `OtpException`, un attaquant pourrait tester des codes OTP indéfiniment car le compteur `tentatives` reviendrait à 0 à chaque rollback.
  2. *Comment est protégé le code OTP en base ?* → Jamais stocké en clair : seul un hash HMAC-SHA256 dépendant de `challengeId + ":" + code` et de la variable `OTP_SECRET` est stocké. Il expire après 5 minutes, est à usage unique, et limité à 5 essais.
  3. *Comment conservez-vous les anciennes conditions d'un contrat ?* → Grâce à la table `versions_contrat` : on ne modifie jamais les montants/dates d'une version passée, on la marque `REMPLACEE` et on insère un nouvel enregistrement `numero + 1`.

---

## Module F5 — Échéances et paiements (Membre 3)

- **Rôle :** suivre les échéances mensuelles générées à l'activation d'un contrat, distinguer strictement les paiements `DECLARE` des paiements `CONFIRME`, détecter les retards, empêcher le surpaiement sous concurrence (`C3`) et recevoir des callbacks prestataires signés HMAC-SHA256 (`S3`).
- **Entités Oracle :** `Echeance`, `Paiement`.
- **Repositories :** `EcheanceRepository`, `PaiementRepository`.
- **Services / Intégration :** `PaiementService`, `PaymentCallbackSignatureService`, `SimulatedPaymentGatewayClient`.
- **Contrôleurs :** `EcheanceApiController`, `EcheanceMvcController`, `PaymentCallbackController`.
- **Vues Thymeleaf :** `echeances/liste.html`, `echeances/detail.html`.
- **Méthodes clés :**
  - `PaiementService.calculerTotalConfirme(...)` et `estEnRetard(...)` : **seuls** les paiements `CONFIRME` réduisent le solde restant.
  - `PaiementService.confirmerPaiement(...)` : verrouille **`Echeance` avant `Paiement`** (`C3`) et rejette tout dépassement de solde.
  - `PaymentCallbackSignatureService.verifierSignature(...)` : recalcule HMAC-SHA256 avec `${PAYMENT_CALLBACK_SECRET:${OTP_SECRET}}` et compare via `MessageDigest.isEqual` (temps constant).
  - `PaiementService.traiterCallback(...)` : idempotent par `referenceExterne` (`dejaTraite = true` si rejeu identique, `409 Conflict` si montant ou échéance incohérent).
- **Questions probables du professeur :**
  1. *Pourquoi une échéance créée n'est-elle jamais comptée comme payée ?* → Une échéance représente une créance attendue (`echeances`), et même un paiement `DECLARE` n'est qu'une promesse ; seul un paiement `CONFIRME` réduit le solde et entre dans les revenus du reporting F7.
  2. *Comment gérez-vous la réception en double d'un webhook de paiement ?* → Verrou `FOR UPDATE` sur l'échéance + contrainte SQL unique sur `reference_externe` + retour `200 OK` avec `dejaTraite = true` sans nouvelle écriture ni nouvel événement Outbox.
  3. *Pourquoi comparer les signatures HMAC avec `MessageDigest.isEqual` ?* → Pour éviter les attaques par analyse temporelle (*timing attacks*).

---

## Module F6 — Maintenance & Incidents (Membre 4)

- **Rôle :** permettre au locataire de déclarer un incident sur un logement sous contrat actif, au gestionnaire de le classer et d'affecter un prestataire, au prestataire d'exécuter l'intervention et soumettre un rapport technique riche dans MongoDB, puis au gestionnaire de clôturer (ou d'appliquer une correction tracée après clôture). Le propriétaire dispose d'une vue en lecture seule sur ses biens.
- **Entités Oracle :** `Incident`, `Intervention`, `CorrectionIntervention`.
- **Document MongoDB :** `RapportTechnique` (`rapports_techniques`).
- **Repositories :** `IncidentRepository`, `InterventionRepository`, `CorrectionInterventionRepository`, `RapportTechniqueRepository`.
- **Services :** `IncidentService`, `InterventionService`, `RapportTechniqueService`.
- **Contrôleurs :** `IncidentController`, `InterventionController`.
- **Vues Thymeleaf :** `incidents/**`, `interventions/**`.
- **Méthodes clés :**
  - `IncidentService.signaler(...)` : vérifie qu'un contrat `ACTIF` lie bien le locataire à ce bien.
  - `InterventionService.avancer(...)` : `AFFECTEE -> EN_COURS -> TERMINEE` ; refuse toute modification directe sur `CLOTUREE`.
  - `InterventionService.corriger(...)` : réservée au `GESTIONNAIRE` sur une intervention `CLOTUREE`, impose un `motif`, enregistre `anciennesValeurs` / `nouvellesValeurs` dans `corrections_intervention` et publie une nouvelle version `v+1` du rapport vers MongoDB.
- **Questions probables du professeur :**
  1. *Comment respectez-vous la règle « une intervention clôturée ne peut être modifiée que par une opération corrective tracée » ?* → `avancer()` rejette le statut `CLOTUREE`. Seul `corriger()` (rôle `GESTIONNAIRE`) est permis : il exige un motif, archive l'état avant/après en Oracle et crée une nouvelle version immuable du rapport technique en MongoDB.

---

## Module transversal — Outbox transactionnel & MongoDB (Membre 4)

- **Rôle :** garantir qu'Oracle (source de vérité transactionnelle) et MongoDB (rapports techniques flexibles et journal d'événements d'activité) restent cohérents sans transaction distribuée 2PC.
- **Entité Oracle :** `OutboxEvent` (`outbox_events` : `PENDING`, `PROCESSING`, `DONE`, `FAILED`, bail `bail_jusqua`).
- **Documents MongoDB :** `RapportTechnique` (`rapports_techniques`), `EvenementActivite` (`evenements_activite`).
- **Classes :** `OutboxService` (`Propagation.MANDATORY`), `OutboxProcessorService` (`@Transactional`), `OutboxSyncWorker` (`@Scheduled` toutes les 5 s), `RapportTechniqueService`, `EvenementActiviteService`.
- **Bug critique corrigé lors de l'audit :** auparavant, `OutboxSyncWorker.executerCycle()` appelait `this.traiterProchain()` dans la même classe, ce qui **contournait le proxy `@Transactional` de Spring** et bloquait les événements à `PENDING`. La séparation dans `OutboxProcessorService` résout définitivement le problème (prouvé par `OutboxOracleMongoIntegrationTest`).
- **Questions probables du professeur :**
  1. *Pourquoi utiliser le pattern Outbox au lieu d'écrire directement dans MongoDB dans le service métier ?* → Parce qu'Oracle et MongoDB ne partagent pas une même transaction ACID. Si MongoDB tombe en panne après le `COMMIT` Oracle, la donnée serait perdue. Avec l'Outbox, l'événement est écrit **dans la même transaction Oracle**, puis projeté de façon asynchrone avec reprise et idempotence.
  2. *Comment garantissez-vous l'idempotence côté MongoDB ?* → `EvenementActivite` a un index unique sur `eventId` (et `_id = eventId`) ; `RapportTechnique` a un index composé unique `(interventionId, version)` et un identifiant déterministe `int-{id}-v{version}`. Rejouer un événement ne crée jamais de doublon.

---

## Module F7 — Reporting patrimonial (Membre 4)

- **Rôle :** présenter au propriétaire (uniquement ses biens) et au gestionnaire (tout le parc) les loyers attendus, revenus confirmés, impayés, échéances en retard, résultat net, taux d'occupation/vacance, coûts d'interventions et séries mensuelles (graphiques Chart.js).
- **Repositories (requêtes JPQL `@Query`) :** `BienRepository.findPourReporting`, `EcheanceRepository.findPourReporting`, `PaiementRepository.findPourReporting`, `VersionContratRepository.findBiensOccupesIds`, `InterventionRepository.findPourReporting`.
- **Service / Contrôleur / Vue :** `ReportingService`, `ReportingController`, `IndicateursResponse`, `templates/reporting/dashboard.html`.
- **Méthode clé :** `ReportingService.calculerIndicateurs(...)` réutilise exactement les helpers financiers de `PaiementService` (`calculerTotalConfirme`, `calculerSoldeRestant`, `estEnRetard`) pour garantir une cohérence absolue entre F5 et F7.
- **Questions probables du professeur :**
  1. *Pourquoi ne pas additionner directement la table `paiements` ?* → Parce qu'elle contient des paiements `DECLARE` et `REFUSE`. Le reporting ne comptabilise que les paiements `CONFIRME`.
  2. *Comment garantissez-vous l'isolation des données d'un propriétaire ?* → Si l'utilisateur connecté est `PROPRIETAIRE`, son `proprietaireId` est injecté dans **toutes** les requêtes JPQL de lecture ; s'il est `GESTIONNAIRE`, ce paramètre est `null`.
