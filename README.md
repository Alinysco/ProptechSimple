# PropTech — Plateforme de Gestion Immobilière (Version Simplifiée)

Application web monolithe **Java 21 / Spring Boot 4 / Spring MVC + REST / Thymeleaf / Oracle + Flyway / MongoDB** couvrant les 7 modules du cahier des charges V3 :

- **F1 — Patrimoine** : biens, équipements, périodes d'indisponibilité, documents privés, affectations agent/bien et archivage logique sécurisé.
- **F2 — Annonces** : brouillons, photos, publication, catalogue filtré et désactivation automatique si indisponible.
- **F3 — Visites & Candidatures** : créneaux agent, demandes et confirmations de visites (verrouillage **C2**), dépôt de dossiers et justificatifs PDF.
- **F4 — Contrats** : brouillon → validé → signé (verrouillage **C1**) → actif (validation atomique par **OTP**), avenants versionnés et journal d'audit.
- **F5 — Finances & Paiements** : génération idempotente des échéances mensuelles, paiements déclarés/confirmés (verrouillage **C3**), détection des retards et callback prestataire signé **HMAC-SHA256** (**S3**).
- **F6 — Maintenance** : signalement d'incidents locataire, affectation prestataire, rapports techniques synchronisés vers **MongoDB** via **Outbox**, et corrections tracées.
- **F7 — Reporting** : loyers attendus, revenus confirmés, impayés, taux d'occupation/vacance, coûts de maintenance et résultat net.

---

## Architecture simplifiée

```text
src/main/java/ma/ensaj/proptech/
├── config/            # Spring Security (chaîne API JWT + chaîne MVC Session/OIDC), JWT, Scheduling
├── controller/
│   ├── api/           # Contrôleurs REST (/api/**)
│   └── mvc/           # Contrôleurs Web Thymeleaf (/patrimoine, /annonces, /contrats, /echeances, /incidents, /interventions, /reporting...)
├── entity/            # Entités JPA Oracle (validées contre Flyway V1..V12)
├── document/          # Documents MongoDB (RapportTechnique, EvenementActivite)
├── dto/               # DTO de requête (@Valid) et de réponse (records Java)
├── exception/         # 5 exceptions simples + 2 handlers globaux (GlobalApiExceptionHandler, GlobalMvcExceptionHandler)
├── integration/       # Simulateur de paiement + signature HMAC-SHA256
├── job/               # OutboxSyncWorker (projection Oracle -> MongoDB avec reprise)
├── repository/        # Repositories Spring Data JPA (Oracle) et MongoDB
├── security/          # UtilisateurCourant (contrôles de rôles & accès centralisés), JWT, OIDC, OTP
└── service/           # Services métier @Transactional + OutboxService unique
```

---

## Démarrage rapide

1. Vérifier que les 5 variables d'environnement système sont définies sur votre poste :
   `ORACLE_PASSWORD`, `JWT_SECRET`, `OTP_SECRET`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`.
2. Démarrer Oracle, MongoDB et Mailpit dans Docker :
   ```powershell
   docker compose up -d
   ```
3. Lancer `ProptechApplication` dans Eclipse. Flyway applique automatiquement `V1` à `V12`.
4. (Optionnel, première fois) Exécuter `scripts/dev/seed_dev.sql` sur Oracle pour créer les 6 comptes de démonstration :
   - `gestionnaire@test.ma` / `Proptech123!`
   - `proprietaire@test.ma` / `Proptech123!`
   - `locataire@test.ma` / `Proptech123!`
   - `agent@test.ma` / `Proptech123!`
   - `candidat@test.ma` / `Proptech123!`
   - `prestataire@test.ma` / `Proptech123!`
5. Ouvrir `http://localhost:8080` (application) et `http://localhost:8025` (Mailpit pour lire les codes OTP).
6. Pour arrêter les bases Docker :
   ```powershell
   docker compose down
   ```

---

## Lancer les tests

- **Tests rapides (sans Oracle ni MongoDB) :**
  ```powershell
  .\mvnw.cmd test "-Dproptech.external-tests=false"
  ```
- **Tests de concurrence réels sur Oracle (`@Tag("external")`) :**
  ```powershell
  .\mvnw.cmd test "-Dtest=ContratConcurrencyOracleTest,PaiementConcurrencyOracleTest"
  ```
