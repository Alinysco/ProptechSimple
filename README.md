# PropTech — Plateforme de Gestion Immobilière (`PropTech33`)

Application web monolithe **Java 21 / Spring Boot 4.2.0 / Spring MVC + REST / Thymeleaf / Oracle XE + Flyway / MongoDB** couvrant les 7 modules du cahier des charges du professeur (*Projet 9 — PropTech*) :

- **F1 — Patrimoine** : biens, équipements, périodes d'indisponibilité (cohérentes avec les contrats actifs), documents privés, affectations agent/bien et archivage logique sécurisé.
- **F2 — Annonces** : brouillons, galerie photo, publication, catalogue filtré et désactivation automatique immédiate lorsqu'un bien devient indisponible ou loué.
- **F3 — Visites & Candidatures** : créneaux agent, demandes et confirmations de visites (verrouillage **C2**), dépôt de dossiers et justificatifs PDF privés.
- **F4 — Contrats** : brouillon → validé → signé (verrouillage **C1**) → actif (validation atomique par **OTP** email), lien FK `fk_contrats_candidature`, avenants versionnés et journal d'audit.
- **F5 — Finances & Paiements** : génération idempotente des échéances mensuelles, paiements déclarés/confirmés (verrouillage **C3**), détection des retards et callback prestataire signé **HMAC-SHA256** (**S3**) sans secret en dur.
- **F6 — Maintenance** : signalement d'incidents locataire, consultation lecture seule pour le propriétaire de ses biens, affectation prestataire, rapports techniques synchronisés vers **MongoDB** via **Outbox** transactionnel, et corrections tracées.
- **F7 — Reporting** : loyers attendus, revenus confirmés, impayés, taux d'occupation/vacance, coûts de maintenance et résultat net.

---

## Architecture simplifiée

```text
src/main/java/ma/ensaj/proptech/
├── config/            # Spring Security (chaîne API JWT + chaîne MVC Session/OIDC + health), JWT durci, Password
├── controller/
│   ├── api/           # Contrôleurs REST (/api/**)
│   └── mvc/           # Contrôleurs Web Thymeleaf
├── entity/            # Entités JPA Oracle (validées contre Flyway V1..V13)
├── document/          # Documents MongoDB (RapportTechnique, EvenementActivite)
├── dto/               # DTO de requête (@Valid) et de réponse (records Java)
├── exception/         # Exceptions métier + GlobalApiExceptionHandler + GlobalMvcExceptionHandler
├── integration/       # Simulateur de paiement + signature HMAC-SHA256
├── job/               # OutboxSyncWorker (@Scheduled -> délègue à OutboxProcessorService)
├── repository/        # Repositories Spring Data JPA (Oracle) et MongoDB
├── security/          # UtilisateurCourant (RBAC & anti-IDOR), JWT, OIDC Google
└── service/           # Services métier @Transactional + OutboxService + OutboxProcessorService
```

---

## Démarrage rapide

1. Vérifier que les variables d'environnement système sont définies :
   `ORACLE_PASSWORD`, `JWT_SECRET`, `OTP_SECRET`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` (et optionnellement `PAYMENT_CALLBACK_SECRET`, qui retombe sur `OTP_SECRET`).
2. Démarrer Oracle, MongoDB et Mailpit dans Docker :
   ```powershell
   docker compose up -d
   ```
3. Lancer `ProptechApplication` dans Eclipse (Java 21). Flyway applique automatiquement `V1` à `V13`.
4. (Première fois) Exécuter `scripts/dev/seed_dev.sql` sur Oracle pour créer les comptes de démonstration (`Proptech123!`).
5. Accès :
   - Application : `http://localhost:8080`
   - Mailpit (lecture des OTP) : `http://localhost:8025`
    - Health check : `http://localhost:8080/actuator/health`
    - Swagger UI : `http://localhost:8080/swagger-ui.html`
    - OpenAPI JSON : `http://localhost:8080/v3/api-docs`
    - OpenAPI YAML : `http://localhost:8080/v3/api-docs.yaml`

---

## Lancer les tests (Java 21)

- **Tests rapides (unitaires, MVC, API, sécurité — sans Docker) :**
  ```powershell
  .\mvnw.cmd test "-Dproptech.external-tests=false"
  ```
- **Tests d'intégration et de concurrence réels (Oracle + MongoDB Docker) :**
  ```powershell
  .\mvnw.cmd test "-Dtest=ContratConcurrencyOracleTest,PaiementConcurrencyOracleTest,VisiteConcurrencyOracleTest,OutboxOracleMongoIntegrationTest"
  ```

---

## Documentation complète (`docs/`)

- [Guide OpenAPI / Swagger UI (connexion JWT, fichiers, callback et tests)](docs/OPENAPI.md)
- [Rapport d'audit et corrections](docs/RAPPORT_AUDIT.md)
- [Matrice de conformité (sujet original du professeur)](docs/MATRICE_CONFORMITE.md)
- [Guide de soutenance pour les 4 membres](docs/GUIDE_SOUTENANCE_4_MEMBRES.md)
- [Guide d'exécution et de tests](docs/GUIDE_EXECUTION_ET_TESTS.md)
- [Diagrammes UML (cas d'utilisation, classes, séquences)](docs/DIAGRAMMES_UML.md)
- [Diagrammes de séquence S1 & S3](docs/UML_SEQUENCES_S1_S3.md)
- [Photographies Signature F2](docs/PHOTOS_SIGNATURE.md)
