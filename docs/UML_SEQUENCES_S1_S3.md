# Diagrammes de séquence UML — Scénarios S1 et S3 (Modules F4 & F5)

Ce document décrit les deux diagrammes de séquence critiques des modules **F4 (Contrats)** et **F5 (Échéances & Paiements)** alignés sur le code réel de `PropTech33`.

Pour l'ensemble des diagrammes UML du projet (cas d'utilisation, classes, S1, S2, S3 et S4), voir [DIAGRAMMES_UML.md](DIAGRAMMES_UML.md).

---

## S1 — Activation de contrat avec OTP (`F4` + `C1` + `Outbox`)

### Règles garanties dans le code
1. **RBAC** : seul un utilisateur `GESTIONNAIRE` actif peut demander un OTP et activer un contrat (`UtilisateurCourant.verifierGestionnaire()`).
2. **Verrouillage global `C1`** : `ContratService.activer` verrouille systématiquement le `Bien` (`BienRepository.findByIdForUpdate`) **avant** le `Contrat` (`ContratRepository.findByIdForUpdate`).
3. **Transition et non-chevauchement** : le contrat doit être `SIGNE` et aucune version `VALIDEE` d'un autre contrat `SIGNE` ou `ACTIF` sur ce bien ne doit chevaucher la période.
4. **Atomicité OTP + `noRollbackFor = OtpException.class`** : `OtpService.verifyAndConsume` vérifie et consomme le code OTP haché en HMAC-SHA256 dans la même transaction Oracle. En cas de mauvais code, le compteur `tentatives` reste incrémenté en base (anti-bruteforce) sans muter le contrat.
5. **Effets atomiques** : passage à `ACTIF`, désactivation immédiate des annonces publiées devenues incompatibles (`AnnonceRepository.trouverPublieesIncompatiblesPourBien`), génération idempotente des échéances mensuelles, journal d'audit (`journaux_audit`) et insertion de `CONTRAT_ACTIVE` dans `outbox_events` (`OutboxService`, `Propagation.MANDATORY`).
6. **Synchronisation asynchrone** : `OutboxSyncWorker` (planifié toutes les 5 s) délègue chaque événement au bean transactionnel `OutboxProcessorService` (évite l'auto-invocation `@Transactional`) qui projette de façon idempotente vers MongoDB (`evenements_activite`).

```mermaid
sequenceDiagram
    autonumber
    actor Gestionnaire
    participant Ctrl as ContratApiController / ContratMvcController
    participant Svc as ContratService
    participant Otp as OtpService
    participant Oracle as Oracle DB
    participant Outbox as OutboxService
    participant Worker as OutboxSyncWorker
    participant Proc as OutboxProcessorService
    participant Mongo as MongoDB (evenements_activite)

    Gestionnaire->>Ctrl: POST /api/contrats/{id}/otp (ou /contrats/{id}/otp)
    Ctrl->>Svc: demanderOtpActivation(contratId)
    Svc->>Otp: generateOtp(gestionnaireId, versionId)
    Otp->>Oracle: INSERT challenges_otp (hash HMAC-SHA256, expiration 5 min)
    Otp-->>Gestionnaire: Envoi code 6 chiffres par SMTP (Mailpit)
    Ctrl-->>Gestionnaire: challengeId + expiration

    Gestionnaire->>Ctrl: POST /api/contrats/{id}/activer {challengeId, code}
    Ctrl->>Svc: activer(contratId, otpRequest)
    Svc->>Oracle: BienRepository.findByIdForUpdate(bienId) [C1]
    Svc->>Oracle: ContratRepository.findByIdForUpdate(contratId)
    Svc->>Oracle: VersionContratRepository.findVersionsActivesPourBien(bienId)
    alt Chevauchement détecté
        Svc-->>Ctrl: throw BusinessException (409 Conflict)
    else Aucun chevauchement
        Svc->>Otp: verifyAndConsume(gestionnaireId, versionId, challengeId, code)
        alt Code invalide / expiré / utilisé / max tentatives
            Otp->>Oracle: Incrémenter tentatives (persisté via noRollbackFor)
            Otp-->>Svc: throw OtpException (400 Bad Request)
        else OTP valide
            Otp->>Oracle: UPDATE challenges_otp SET utilise = 1
            Svc->>Oracle: UPDATE contrats SET statut = 'ACTIF'
            Svc->>Oracle: Désactiver annonces publiées incompatibles
            Svc->>Oracle: INSERT echeances manquantes (idempotent)
            Svc->>Oracle: INSERT journaux_audit (ACTIVATION_CONTRAT)
            Svc->>Outbox: publier("CONTRAT_ACTIVE", "CONTRAT", contratId, payload)
            Outbox->>Oracle: INSERT outbox_events (PENDING)
            Svc-->>Ctrl: ContratResponse (ACTIF)
        end
    end

    loop Toutes les 5s (@Scheduled)
        Worker->>Proc: traiterProchain() [@Transactional via proxy]
        Proc->>Oracle: reserverAvecBail(PROCESSING)
        Proc->>Mongo: EvenementActiviteService.projeterDepuisOutbox(...)
        Proc->>Oracle: UPDATE outbox_events SET statut = 'DONE'
    end
```

---

## S3 — Callback paiement HMAC-SHA256, idempotence et contrôle de solde (`F5` + `C3` + `Outbox`)

### Règles garanties dans le code
1. **Endpoint dédié** : `POST /api/integrations/paiements/callback` (hors JWT, protégé par `X-Payment-Signature`).
2. **Secret externalisé** : `app.payment.callback-secret` est lu depuis `${PAYMENT_CALLBACK_SECRET:${OTP_SECRET}}` sans valeur secrète codée en dur dans le code.
3. **Vérification avant accès base** : `PaymentCallbackSignatureService.verifierSignature` compare les HMAC-SHA256 en temps constant (`MessageDigest.isEqual`). Une signature absente ou invalide renvoie `401 Unauthorized`.
4. **Verrouillage `C3` et idempotence** : `PaiementService.traiterCallback` verrouille l'échéance (`EcheanceRepository.findByIdForUpdate`), vérifie la cohérence `echeanceId` / `montant` si `referenceExterne` existe déjà, renvoie `dejaTraite = true` en cas de doublon identique, et contrôle `montant <= soldeRestant` avant toute confirmation.
5. **Outbox atomique** : `PAIEMENT_CONFIRME` ou `PAIEMENT_REFUSE` est inséré dans `outbox_events` dans la même transaction Oracle.

```mermaid
sequenceDiagram
    autonumber
    participant Sim as SimulatedPaymentGatewayClient
    participant Ctrl as PaymentCallbackController
    participant Sig as PaymentCallbackSignatureService
    participant Svc as PaiementService
    participant Oracle as Oracle DB
    participant Outbox as OutboxService
    participant Worker as OutboxSyncWorker / OutboxProcessorService
    participant Mongo as MongoDB (evenements_activite)

    Sim->>Ctrl: POST /api/integrations/paiements/callback + X-Payment-Signature
    Ctrl->>Sig: verifierSignature(request, signature)
    alt Signature absente ou invalide
        Sig-->>Ctrl: throw UnauthorizedException (401)
    else Signature valide
        Ctrl->>Svc: traiterCallback(request)
        Svc->>Oracle: EcheanceRepository.findByIdForUpdate(echeanceId) [C3]
        Svc->>Oracle: PaiementRepository.findByReferenceExterne(ref)
        alt Référence existante
            alt Échéance ou montant différent
                Svc-->>Ctrl: throw BusinessException (409 Conflict)
            else Statut identique (doublon réseau)
                Svc-->>Ctrl: PaymentCallbackResponse(dejaTraite = true)
            else DECLARE -> CONFIRME / REFUSE
                Svc->>Oracle: Vérifier solde restant si CONFIRME
                Svc->>Oracle: UPDATE paiements
                Svc->>Outbox: publier(PAIEMENT_CONFIRME/REFUSE)
                Svc-->>Ctrl: PaymentCallbackResponse(dejaTraite = false)
            end
        else Nouveau paiement
            Svc->>Oracle: Vérifier solde restant si CONFIRME
            Svc->>Oracle: INSERT paiements (mode SIMULATEUR)
            Svc->>Outbox: publier(PAIEMENT_CONFIRME/REFUSE)
            Svc-->>Ctrl: PaymentCallbackResponse(dejaTraite = false)
        end
        Worker->>Mongo: Projection idempotente asynchrone -> DONE
    end
```
