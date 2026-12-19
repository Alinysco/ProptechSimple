# Diagrammes de séquence UML — Scénarios S1 et S3 (Membre 3 — Modules F4 & F5)

Ce document formalise les deux diagrammes de séquence critiques assignés au **Membre 3** selon le *Cahier des charges PropTech V3* :

- **S1 — Activation de contrat avec OTP et contrôle de chevauchement (C1)**
- **S3 — Callback paiement authentifié HMAC-SHA256, idempotence et contrôle de solde (C3)**

Chaque participant, méthode, verrou Oracle (`PESSIMISTIC_WRITE`), code HTTP et événement Outbox correspond exactement à l'implémentation présente dans le projet.

---

## S1 — Activation de contrat avec OTP (`F4` + `C1` + `Outbox`)

### Règles métier et techniques garanties
1. **Contrôle d'accès (`RBAC`)** : seul un utilisateur authentifié avec le rôle `GESTIONNAIRE` actif peut demander un OTP et activer un contrat.
2. **Ordre global de verrouillage (`C1`)** : `ContratService.activer` verrouille systématiquement le `Bien` (`SELECT ... FROM biens WHERE id = ? FOR UPDATE`) **avant** le `Contrat` (`findByIdForUpdate`) afin d'éviter tout interblocage (*deadlock*) et de sérialiser deux activations ou signatures concurrentes sur un même bien.
3. **Transition et absence de chevauchement** : le contrat doit être au statut `SIGNE` (`ContratTransitionValidator`) et aucune autre version `VALIDEE` d'un contrat `SIGNE` ou `ACTIF` sur ce bien ne doit chevaucher la période (`ContratChevauchementValidator`).
4. **Atomicité OTP + `noRollbackFor = OtpException.class`** : `OtpService.verifyAndConsume` vérifie et consomme le challenge OTP **dans la même transaction Oracle** que le passage du contrat à `ACTIF`. En cas de mauvais code, `noRollbackFor = OtpException.class` conserve l'incrément du compteur d'échecs en base (anti-bruteforce) tout en n'ayant encore muté aucun état du contrat.
5. **Génération idempotente des échéances, audit et Outbox** : dans la même transaction, le service génère les échéances mensuelles manquantes (`EcheanceGenerator`), journalise l'action dans `journaux_audit`, et insère l'événement `CONTRAT_ACTIVE` dans `outbox_events` (`OracleOutboxEventPublisher`, `Propagation.MANDATORY`), projeté ensuite de manière asynchrone vers MongoDB (`evenements_activite`) par `OutboxSyncWorker`.

```mermaid
sequenceDiagram
    autonumber
    actor Gestionnaire
    participant Ctrl as ContratApiController / ContratMvcController
    participant Sec as Spring Security & UtilisateurCourant
    participant Svc as ContratService
    participant Otp as OtpService
    participant Oracle as Oracle DB (JPA / Verrous)
    participant Outbox as OracleOutboxEventPublisher
    participant Worker as OutboxSyncWorker -> MongoDB

    rect rgb(245, 248, 255)
        Note over Gestionnaire,Oracle: Phase 1 — Demande du challenge OTP (contrat au statut SIGNE)
        Gestionnaire->>Ctrl: POST /api/contrats/{id}/otp-activation (ou /contrats/{id}/otp-activation)
        Ctrl->>Sec: Vérifier JWT / Session + rôle GESTIONNAIRE
        Sec-->>Ctrl: Utilisateur GESTIONNAIRE actif
        Ctrl->>Svc: demanderOtpActivation(contratId)
        Svc->>Oracle: Charger Contrat + VersionContrat courante (VALIDEE)
        Svc->>Svc: ContratTransitionValidator.validerTransition(statut, ACTIF)
        Svc->>Otp: generateOtp(gestionnaireId, versionId)
        Otp->>Oracle: Insérer OtpChallenge (hash, expiration, 0 tentative)
        Otp-->>Gestionnaire: Envoi du code OTP par email (Mailpit SMTP)
        Otp-->>Ctrl: OtpResponse(challengeId, expiresAt)
        Ctrl-->>Gestionnaire: 200 OK (challengeId) / Redirection détail contrat
    end

    rect rgb(245, 255, 248)
        Note over Gestionnaire,Worker: Phase 2 — Activation atomique avec verrou C1 et consommation OTP
        Gestionnaire->>Ctrl: POST /api/contrats/{id}/activer {challengeId, code}
        Ctrl->>Sec: Vérifier JWT / Session + rôle GESTIONNAIRE
        Sec-->>Ctrl: Utilisateur GESTIONNAIRE actif
        Ctrl->>Svc: activer(contratId, otpRequest)
        Note over Svc: @Transactional(noRollbackFor = OtpException.class)

        Svc->>Oracle: BienRepository.findByIdForUpdate(bienId) [SELECT ... FOR UPDATE]
        Note right of Oracle: Verrou pessimiste C1 sur la ligne BIENS (sérialise les concurrents)
        Svc->>Oracle: ContratRepository.findByIdForUpdate(contratId)
        Svc->>Svc: validerTransition(contrat.statut, ACTIF)
        Svc->>Oracle: VersionContratRepository.findVersionsActivesPourBien(bienId)
        Svc->>Svc: ContratChevauchementValidator.verifierAbsenceConflit(...)

        alt Conflit de chevauchement détecté (C1)
            Svc-->>Ctrl: throw ConflitContratException (Rollback transaction + libération verrou)
            Ctrl-->>Gestionnaire: 409 Conflict (ApiErrorResponse / message flash)
        else Aucun chevauchement
            Svc->>Otp: verifyAndConsume(gestionnaireId, versionId, challengeId, code)
            Otp->>Oracle: Lire/vérifier challenge OTP (hash, expiration, tentatives, contexte)

            alt Code OTP invalide / expiré / déjà utilisé / max tentatives
                Otp->>Oracle: Incrémenter tentatives (persisté grâce à noRollbackFor = OtpException.class)
                Otp-->>Svc: OtpVerificationResult != SUCCESS
                Svc-->>Ctrl: throw OtpException (aucune mutation sur Contrat)
                Ctrl-->>Gestionnaire: 400 Bad Request (ApiErrorResponse / message flash)
            else OTP valide (SUCCESS)
                Otp->>Oracle: Marquer challenge consommé (used = true)
                Svc->>Oracle: UPDATE contrats SET statut = 'ACTIF'
                Svc->>Svc: EcheanceGenerator.genererEcheances(version, periodesExistantes)
                Svc->>Oracle: INSERT echeances manquantes (idempotent via uk_echeances_contrat_periode)
                Svc->>Oracle: INSERT journaux_audit (action = 'ACTIVATION_CONTRAT')
                Svc->>Outbox: publier("CONTRAT_ACTIVE", "CONTRAT", contratId, payload)
                Outbox->>Oracle: INSERT outbox_events (statut = 'PENDING', payload JSON v1)
                Note over Oracle: COMMIT atomique + libération du verrou PESSIMISTIC_WRITE
                Svc-->>Ctrl: ContratResponse (statut = ACTIF)
                Ctrl-->>Gestionnaire: 200 OK / Redirection détail contrat
                Worker-->>Oracle: Poll asynchrone + bail PROCESSING
                Worker-->>Worker: Projection idempotente vers MongoDB (evenements_activite) + statut DONE
            end
        end
    end
```

---

## S3 — Callback paiement authentifié, idempotence et contrôle de solde (`F5` + `C3` + `Outbox`)

### Règles métier et techniques garanties
1. **Endpoint prestataire dédié** : `POST /api/integrations/paiements/callback` est autorisé sans JWT utilisateur dans `SecurityConfig`, mais protégé par une signature cryptographique **HMAC-SHA256** portée dans l'en-tête HTTP `X-Payment-Signature`.
2. **Authentification avant tout accès base** : `PaymentCallbackSignatureService.verifierSignature` recalcule le HMAC sur le payload canonique (`referenceExterne|echeanceId|montant(scale=2)|statut`) et compare les digests en temps constant (`MessageDigest.isEqual`). Une signature absente ou invalide renvoie immédiatement **`401 Unauthorized`** sans toucher Oracle.
3. **Verrouillage C3 et idempotence** : `PaiementService.traiterCallback` verrouille l'échéance cible (`EcheanceRepository.findByIdForUpdate`, `SELECT ... FROM echeances WHERE id = ? FOR UPDATE`) avant toute lecture/écriture sur `paiements`. Deux callbacks concurrents sur la même échéance (ou avec la même `referenceExterne`) sont donc strictement sérialisés par Oracle.
4. **Contrôle d'intégrité et solde (`C3`)** :
   - Si la `referenceExterne` existe déjà : on vérifie la cohérence de `echeanceId` et du `montant` (sinon `409 Conflict`). Si le statut enregistré est déjà identique au callback, la réponse retourne **`200 OK` avec `dejaTraite = true`** sans dupliquer d'écriture ni d'événement Outbox.
   - Si le callback confirme un paiement (existant `DECLARE` ou nouveau), `PaiementSoldeCalculator` vérifie que `montant <= soldeRestant` (où `soldeRestant = echeance.montant - SUM(paiements CONFIRME)`), empêchant tout surpaiement même sous concurrence.
5. **Publication Outbox atomique** : toute confirmation ou refus effectif insère `PAIEMENT_CONFIRME` ou `PAIEMENT_REFUSE` dans `outbox_events` dans la même transaction Oracle.

```mermaid
sequenceDiagram
    autonumber
    participant Sim as Simulateur Prestataire (SimulatedPaymentGatewayClient)
    participant Ctrl as PaymentCallbackController
    participant Sig as PaymentCallbackSignatureService
    participant Svc as PaiementService (PaiementCallbackHandler)
    participant Calc as PaiementSoldeCalculator
    participant Oracle as Oracle DB (JPA / Verrous)
    participant Outbox as OracleOutboxEventPublisher
    participant Worker as OutboxSyncWorker -> MongoDB

    Sim->>Ctrl: POST /api/integrations/paiements/callback<br/>Header: X-Payment-Signature (HMAC-SHA256)<br/>Body: PaymentCallbackRequest
    Ctrl->>Ctrl: Validation Bean Validation (@Valid)
    Ctrl->>Sig: verifierSignature(request, signatureHeader)
    Sig->>Sig: Recalcul HMAC-SHA256(payload canonique) + MessageDigest.isEqual()

    alt Signature absente ou invalide
        Sig-->>Ctrl: throw SignaturePaiementInvalideException
        Ctrl-->>Sim: 401 Unauthorized (ApiErrorResponse)
    else Signature valide
        Ctrl->>Svc: traiterCallback(request)
        Note over Svc: @Transactional

        Svc->>Oracle: EcheanceRepository.findByIdForUpdate(echeanceId) [SELECT ... FOR UPDATE]
        Note right of Oracle: Verrou pessimiste C3 sur la ligne ECHEANCES (sérialise C3 et S3)
        Svc->>Oracle: PaiementRepository.findByReferenceExterne(referenceExterne)

        alt Paiement existant avec même referenceExterne
            Svc->>Svc: Vérifier cohérence echeanceId et montant
            alt Incohérence d'échéance, de montant ou transition impossible
                Svc-->>Ctrl: throw PaiementInvalideException (Rollback + libération verrou)
                Ctrl-->>Sim: 409 Conflict (ApiErrorResponse)
            else Statut déjà identique (rejeu / doublon réseau)
                Svc-->>Ctrl: PaymentCallbackResponse(dejaTraite = true)
                Ctrl-->>Sim: 200 OK (traitement idempotent, aucune réécriture)
            else Paiement DECLARE -> CONFIRME ou REFUSE
                opt statut == CONFIRME
                    Svc->>Oracle: Lire paiements existants de l'échéance
                    Svc->>Calc: calculerSoldeRestant() + validerMontantPaiement(montant, soldeRestant)
                end
                Svc->>Oracle: UPDATE paiements (statut, dateConfirmation, motif)
                Svc->>Outbox: publier("PAIEMENT_CONFIRME" / "PAIEMENT_REFUSE", "PAIEMENT", paiementId, payload)
                Outbox->>Oracle: INSERT outbox_events (statut = 'PENDING', payload JSON v1)
                Note over Oracle: COMMIT atomique + libération verrou
                Svc-->>Ctrl: PaymentCallbackResponse(dejaTraite = false)
                Ctrl-->>Sim: 200 OK
            end
        else Nouveau paiement issu du callback
            opt statut == CONFIRME
                Svc->>Oracle: Lire paiements existants de l'échéance
                Svc->>Calc: calculerSoldeRestant() + validerMontantPaiement(montant, soldeRestant)
                alt Montant supérieur au solde restant (C3)
                    Calc-->>Svc: throw PaiementInvalideException (Rollback + libération verrou)
                    Svc-->>Ctrl: PaiementInvalideException
                    Ctrl-->>Sim: 409 Conflict (ApiErrorResponse)
                end
            end
            Svc->>Oracle: INSERT paiements (mode = 'SIMULATEUR', referenceExterne unique)
            Svc->>Outbox: publier("PAIEMENT_CONFIRME" / "PAIEMENT_REFUSE", "PAIEMENT", paiementId, payload)
            Outbox->>Oracle: INSERT outbox_events (statut = 'PENDING', payload JSON v1)
            Note over Oracle: COMMIT atomique + libération verrou
            Svc-->>Ctrl: PaymentCallbackResponse(dejaTraite = false)
            Ctrl-->>Sim: 200 OK
            Worker-->>Oracle: Poll asynchrone + bail PROCESSING
            Worker-->>Worker: Projection idempotente vers MongoDB (evenements_activite) + statut DONE
        end
    end
```

---

## Preuves de vérification associées

| Exigence | Test automatisé associé | Nature |
| :--- | :--- | :--- |
| **S1 — Activation OTP + C1 + Audit + Outbox** | `ContratServiceTest`, `ContratApiControllerTest`, `ContratEcheanceMvcTest` | Unitaires / MockMvc |
| **C1 — Concurrence réelle sur un même `Bien`** | `ContratConcurrencyOracleTest` (`@Tag("external")`) | Multithread Oracle réel (`FOR UPDATE`) |
| **S3 — Signature HMAC-SHA256 & idempotence HTTP** | `PaymentCallbackSignatureServiceTest`, `PaymentCallbackControllerTest` | Unitaires / MockMvc |
| **C3 + S3 — Concurrence réelle sur une même `Echeance`** | `PaiementConcurrencyOracleTest` (`@Tag("external")`) | Multithread Oracle réel (`FOR UPDATE`) |
| **Pattern Outbox Oracle -> Worker MongoDB** | `OracleOutboxEventPublisherTest`, `OutboxSyncWorkerTest` | Unitaires / Intégration worker |
