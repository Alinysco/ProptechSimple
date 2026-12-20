# Guide d'exécution et de tests — PropTech

Ce guide explique pas à pas comment configurer, démarrer et tester l'application **PropTech** (`PropTech33`) en local.

---

## 1. Prérequis

- **Java 21 (JDK 21)** installé (ex. `C:\Program Files\Java\jdk-21.0.11+10`).
- **Docker Desktop** démarré (pour Oracle XE 21, MongoDB 7 et Mailpit).
- **Eclipse IDE** (ou terminal PowerShell avec le Maven Wrapper `mvnw.cmd`).
- Aucun fichier `.env` n'est utilisé : les secrets passent par des **variables d'environnement système**.

---

## 2. Variables d'environnement requises

Avant de lancer Docker ou Spring Boot, vérifier que ces variables existent sur le poste :

| Variable | Obligatoire | Rôle |
| :--- | :--- | :--- |
| `ORACLE_PASSWORD` | Oui | Mot de passe Oracle (compte applicatif `proptech` et admin conteneur Docker) |
| `JWT_SECRET` | Oui | Clé secrète Base64 (au moins **32 octets** après décodage) pour signer les JWT HS256 |
| `OTP_SECRET` | Oui | Clé secrète Base64 (au moins **32 octets** après décodage) pour hacher les codes OTP (HMAC-SHA256) |
| `GOOGLE_CLIENT_ID` | Oui | Identifiant client OAuth 2.0 / OIDC Google |
| `GOOGLE_CLIENT_SECRET` | Oui | Secret client OAuth 2.0 / OIDC Google |
| `PAYMENT_CALLBACK_SECRET` | Optionnel | Secret HMAC-SHA256 du webhook paiement (`${PAYMENT_CALLBACK_SECRET:${OTP_SECRET}}`, au moins 16 caractères). Utilise `OTP_SECRET` si non défini |

Vérification rapide sous PowerShell (sans afficher les valeurs secrètes) :
```powershell
foreach ($v in 'ORACLE_PASSWORD','JWT_SECRET','OTP_SECRET','GOOGLE_CLIENT_ID','GOOGLE_CLIENT_SECRET') {
    Write-Host "$v : present=$(Test-Path "Env:$v")"
}
```

---

## 3. Démarrer les bases Docker

Depuis la racine `C:\Users\XPRISTO\git\PropTech33` :
```powershell
docker compose up -d
docker compose ps
```

Services démarrés :
- **Oracle XE 21** : `localhost:1522/XEPDB1` (utilisateur `proptech`)
- **MongoDB 7.0** : `mongodb://localhost:27017/proptech`
- **Mailpit (SMTP)** : `localhost:1025` (interface web de lecture des emails OTP : `http://localhost:8025`)

Pour arrêter sans perdre les données (les volumes `oracle-data` et `mongodb-data` sont conservés) :
```powershell
docker compose down
```

---

## 4. Démarrer Spring Boot

### Option A — Depuis Eclipse
1. Vérifier que le projet utilise **JDK 21**.
2. Lancer `ma.ensaj.proptech.ProptechApplication` (*Run As → Spring Boot App* ou *Java Application*).
3. **Flyway** applique automatiquement les migrations **`V1` à `V13`** au démarrage.

### Option B — Depuis PowerShell
```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.11+10'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
Set-Location 'C:\Users\XPRISTO\git\PropTech33'
.\mvnw.cmd spring-boot:run
```

---

## 5. Charger les données de démonstration (première fois uniquement)

Après un premier démarrage (tables créées par Flyway), exécuter `scripts/dev/seed_dev.sql` sur Oracle (SQL Developer ou `sqlplus` connecté en `proptech`). Ce script est rejouable et ne crée que les lignes manquantes.

```powershell
Get-Content 'C:\Users\XPRISTO\git\PropTech33\scripts\dev\seed_dev.sql' | docker exec -i proptech33-oracle-1 bash -c 'sqlplus -s proptech/"$APP_USER_PASSWORD"@//localhost:1521/XEPDB1'
```

---

## 6. Accès et comptes de démonstration

- **Application Web :** `http://localhost:8080`
- **Connexion :** `http://localhost:8080/login` (locale ou Google OIDC)
- **Inscription (crée un `CANDIDAT`) :** `http://localhost:8080/register`
- **Mailpit (codes OTP) :** `http://localhost:8025`
- **Health check (public) :** `http://localhost:8080/actuator/health`

**Mot de passe de tous les comptes de démonstration :** `Proptech123!`

| Email | Rôle | Espace principal |
| :--- | :--- | :--- |
| `gestionnaire@test.ma` | `GESTIONNAIRE` | `/dashboard`, `/patrimoine/biens`, `/contrats`, `/echeances`, `/incidents`, `/interventions`, `/reporting` |
| `proprietaire@test.ma` | `PROPRIETAIRE` | `/dashboard`, `/patrimoine/biens`, `/contrats`, `/echeances`, `/incidents`, `/interventions`, `/reporting` |
| `locataire@test.ma` | `LOCATAIRE` | `/dashboard`, `/contrats`, `/echeances`, `/incidents`, `/incidents/nouveau` |
| `agent@test.ma` | `AGENT` | `/espace-agent/dashboard`, `/patrimoine/biens`, `/annonces/mes-annonces`, `/annonces/catalogue`, `/creneaux-agents`, `/visites`, `/candidatures` |
| `candidat@test.ma` | `CANDIDAT` | `/annonces/catalogue`, `/visites`, `/candidatures` |
| `prestataire@test.ma` | `PRESTATAIRE` | `/dashboard`, `/interventions` |
| `prestataire2@test.ma` | `PRESTATAIRE` | `/dashboard`, `/interventions` |

---

## 7. Lancer les tests automatisés

### Tests unitaires, MVC, API et sécurité (sans Docker)
```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.11+10'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
Set-Location 'C:\Users\XPRISTO\git\PropTech33'
.\mvnw.cmd test "-Dproptech.external-tests=false"
```

### Tests d'intégration et de concurrence réels (Oracle + MongoDB Docker requis)
```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.11+10'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
Set-Location 'C:\Users\XPRISTO\git\PropTech33'
.\mvnw.cmd test "-Dtest=ContratConcurrencyOracleTest,PaiementConcurrencyOracleTest,VisiteConcurrencyOracleTest,OutboxOracleMongoIntegrationTest"
```

---

## 8. Procédure de démonstration bout-en-bout (F1 → F7)

1. **F1 (Gestionnaire)** : créer ou consulter un bien (`/patrimoine/biens`), ajouter un équipement, une période d'indisponibilité, un document PDF et affecter `agent@test.ma`.
2. **F2 (Agent)** : créer un brouillon d'annonce (`/annonces/nouveau`), ajouter une photo et publier ; vérifier sa présence dans `/annonces/catalogue`.
3. **F3 (Agent + Candidat)** : l'agent ajoute un créneau (`/creneaux-agents`), le candidat demande une visite (`/visites/demander`), l'agent la confirme ; le candidat dépose une candidature + PDF (`/candidatures`), l'agent la passe `EN_ETUDE` puis `ACCEPTEE`.
4. **F4 (Gestionnaire)** : créer un contrat (`/contrats/nouveau`), le valider, le signer (`C1`), cliquer **Envoyer un code OTP**, lire le code à 6 chiffres dans **Mailpit** (`http://localhost:8025`), puis activer le contrat (les échéances mensuelles sont générées automatiquement).
5. **F5 (Gestionnaire)** : ouvrir une échéance (`/echeances`), déclarer un paiement (ne réduit pas le solde tant que `DECLARE`), puis le confirmer (met à jour le solde).
6. **F6 (Locataire → Gestionnaire → Prestataire)** : le locataire signale un incident (`/incidents/nouveau`), le gestionnaire affecte `prestataire@test.ma`, le prestataire démarre puis termine avec coût et rapport technique (`outbox_events` → MongoDB `rapports_techniques`), le gestionnaire clôture ; vérifier la consultation lecture seule côté `proprietaire@test.ma`.
7. **F7 (Propriétaire / Gestionnaire)** : ouvrir `/reporting` et vérifier les loyers attendus, revenus confirmés, impayés, taux d'occupation et coûts de maintenance.
