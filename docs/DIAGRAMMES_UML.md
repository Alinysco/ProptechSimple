# Diagrammes UML — Projet PropTech

Ce document regroupe les diagrammes UML exigés par le cahier des charges du professeur (*Exigences obligatoires pour chaque équipe*, p. 19) :
- Cas d'utilisation (6 rôles, modules F1 à F7)
- Diagramme de classes (entités Oracle JPA + documents MongoDB)
- Diagrammes de séquence des scénarios critiques (**S1**, **S2**, **S3**, **S4**)

---

## 1. Diagramme de cas d'utilisation

```mermaid
flowchart LR
    PRO["Propriétaire"]
    LOC["Locataire"]
    AGT["Agent immobilier"]
    GES["Gestionnaire locatif"]
    PRE["Prestataire"]
    CAN["Candidat"]

    subgraph F1["F1 - Patrimoine immobilier"]
        UC1["Créer / modifier / archiver un bien"]
        UC2["Gérer équipements, indisponibilités et documents"]
        UC3["Affecter un agent à un bien"]
        UC4["Consulter ses biens autorisés"]
    end

    subgraph F2["F2 - Annonces immobilières"]
        UC5["Créer / modifier / publier / désactiver une annonce"]
        UC6["Gérer la galerie photo"]
        UC7["Rechercher dans le catalogue filtré"]
    end

    subgraph F3["F3 - Visites et candidatures"]
        UC8["Définir ses créneaux de disponibilité"]
        UC9["Demander / annuler une visite"]
        UC10["Confirmer / refuser / enregistrer le résultat d'une visite (C2)"]
        UC11["Déposer une candidature et des justificatifs PDF"]
        UC12["Instruire et décider une candidature"]
    end

    subgraph F4["F4 - Contrats de location"]
        UC13["Créer / valider / signer un contrat (C1)"]
        UC14["Activer un contrat par OTP email"]
        UC15["Créer un avenant versionné et consulter l'audit"]
        UC16["Consulter son contrat"]
    end

    subgraph F5["F5 - Échéances et paiements"]
        UC17["Consulter échéances, soldes et retards"]
        UC18["Déclarer / confirmer / refuser un paiement (C3)"]
        UC19["Traiter un callback prestataire HMAC-SHA256 (S3)"]
    end

    subgraph F6["F6 - Maintenance"]
        UC20["Signaler un incident"]
        UC21["Classer l'incident et affecter un prestataire"]
        UC22["Démarrer / terminer une intervention + rapport MongoDB"]
        UC23["Clôturer / corriger de manière tracée"]
        UC24["Consulter incidents et interventions de ses biens"]
    end

    subgraph F7["F7 - Reporting"]
        UC25["Consulter loyers, impayés, occupation et coûts"]
    end

    GES --> UC1
    GES --> UC2
    GES --> UC3
    GES --> UC4
    GES --> UC13
    GES --> UC14
    GES --> UC15
    GES --> UC17
    GES --> UC18
    GES --> UC21
    GES --> UC23
    GES --> UC25

    PRO --> UC4
    PRO --> UC16
    PRO --> UC17
    PRO --> UC24
    PRO --> UC25

    AGT --> UC4
    AGT --> UC5
    AGT --> UC6
    AGT --> UC7
    AGT --> UC8
    AGT --> UC10
    AGT --> UC12

    CAN --> UC7
    CAN --> UC9
    CAN --> UC11

    LOC --> UC16
    LOC --> UC17
    LOC --> UC20

    PRE --> UC22
```

---

## 2. Diagramme de classes (Oracle JPA & MongoDB)

```mermaid
classDiagram
    class Role {
        +Long id
        +String nom
    }

    class Utilisateur {
        +Long id
        +String email
        +String passwordHash
        +boolean actif
    }

    class IdentiteExterne {
        +Long id
        +String issuer
        +String subject
    }

    class ChallengeOtp {
        +Long id
        +String hash
        +LocalDateTime expiration
        +int tentatives
        +boolean utilise
        +String action
        +Long versionContratId
    }

    class Bien {
        +Long id
        +String reference
        +String adresse
        +String ville
        +String type
        +BigDecimal surface
        +boolean actif
    }

    class AffectationAgentBien {
        +Long id
        +boolean actif
    }

    class Equipement {
        +Long id
        +String nom
        +String etat
    }

    class Disponibilite {
        +Long id
        +LocalDate debut
        +LocalDate fin
        +String motif
        +boolean bloquante
    }

    class Document {
        +Long id
        +ContexteDocument contexte
        +Long candidatureId
        +String nomOriginal
        +String cleStockage
        +String typeContenu
        +long tailleOctets
    }

    class Annonce {
        +Long id
        +String titre
        +String conditions
        +BigDecimal loyer
        +BigDecimal charges
        +LocalDate dateDisponibilite
        +StatutAnnonce statut
    }

    class PhotoAnnonce {
        +Long id
        +int rang
    }

    class CreneauAgent {
        +Long id
        +LocalDateTime debut
        +LocalDateTime fin
    }

    class Visite {
        +Long id
        +LocalDateTime debut
        +LocalDateTime fin
        +StatutVisite statut
        +String resultat
    }

    class Candidature {
        +Long id
        +StatutCandidature statut
        +LocalDateTime dateDepot
        +String commentaire
    }

    class Contrat {
        +Long id
        +String reference
        +StatutContrat statut
        +Long candidatureId
        +LocalDateTime creeLe
    }

    class VersionContrat {
        +Long id
        +Integer numero
        +LocalDate dateDebut
        +LocalDate dateFin
        +BigDecimal loyer
        +BigDecimal charges
        +Integer jourEcheance
        +StatutVersionContrat statut
        +LocalDate dateEffet
        +String motif
    }

    class Echeance {
        +Long id
        +String periode
        +BigDecimal montant
        +LocalDate dateLimite
    }

    class Paiement {
        +Long id
        +BigDecimal montant
        +StatutPaiement statut
        +String referenceExterne
        +String modePaiement
        +LocalDateTime dateVersement
        +LocalDateTime dateConfirmation
    }

    class JournalAudit {
        +Long id
        +String action
        +LocalDateTime dateAction
        +String details
    }

    class Incident {
        +Long id
        +String description
        +String categorie
        +String priorite
        +String statut
        +LocalDateTime dateSignalement
    }

    class Intervention {
        +Long id
        +String description
        +LocalDate dateDebut
        +LocalDate dateFin
        +BigDecimal cout
        +String statut
    }

    class CorrectionIntervention {
        +Long id
        +String motif
        +String anciennesValeurs
        +String nouvellesValeurs
        +LocalDateTime dateCorrection
    }

    class OutboxEvent {
        +String id
        +String typeEvenement
        +String typeAgregat
        +Long agregatId
        +String payload
        +StatutOutbox statut
        +int tentatives
        +LocalDateTime prochaineReprise
        +LocalDateTime bailJusqua
    }

    class RapportTechniqueMongo {
        <<MongoDB: rapports_techniques>>
        +String id
        +Long interventionId
        +int version
        +String categorie
        +String observations
        +List checklist
        +List referencesPieces
        +Map detailsCategorie
    }

    class EvenementActiviteMongo {
        <<MongoDB: evenements_activite>>
        +String id
        +String eventId
        +String type
        +String typeAgregat
        +Long aggregateId
        +LocalDateTime date
        +Map payload
    }

    Role "1" -- "*" Utilisateur
    Utilisateur "1" -- "*" IdentiteExterne
    Utilisateur "1" -- "*" ChallengeOtp
    Utilisateur "1" -- "*" Bien : propriétaire
    Bien "1" -- "*" AffectationAgentBien
    Utilisateur "1" -- "*" AffectationAgentBien : agent
    Bien "1" -- "*" Equipement
    Bien "1" -- "*" Disponibilite
    Bien "1" -- "*" Document
    Bien "1" -- "*" Annonce
    Utilisateur "1" -- "*" Annonce : agent
    Annonce "1" -- "*" PhotoAnnonce
    PhotoAnnonce "1" -- "1" Document
    Utilisateur "1" -- "*" CreneauAgent : agent
    Annonce "1" -- "*" Visite
    Utilisateur "1" -- "*" Visite : candidat/agent
    Annonce "1" -- "*" Candidature
    Utilisateur "1" -- "*" Candidature : candidat
    Candidature "0..1" -- "0..1" Contrat : fk_contrats_candidature
    Bien "1" -- "*" Contrat
    Utilisateur "1" -- "*" Contrat : locataire/gestionnaire
    Contrat "1" -- "*" VersionContrat
    Contrat "1" -- "*" Echeance
    Echeance "1" -- "*" Paiement
    Contrat "1" -- "*" JournalAudit
    Bien "1" -- "*" Incident
    Utilisateur "1" -- "*" Incident : locataire
    Incident "1" -- "*" Intervention
    Utilisateur "1" -- "*" Intervention : prestataire
    Intervention "1" -- "*" CorrectionIntervention
    OutboxEvent ..> RapportTechniqueMongo : projette (INTERVENTION)
    OutboxEvent ..> EvenementActiviteMongo : projette (VISITE/CANDIDATURE/CONTRAT/PAIEMENT)
```

---

## 3. Diagrammes de séquence critiques

Les scénarios **S1** (activation de contrat avec OTP + verrou `C1`) et **S3** (callback paiement HMAC-SHA256 + idempotence + verrou `C3`) sont détaillés dans [UML_SEQUENCES_S1_S3.md](UML_SEQUENCES_S1_S3.md).

### S2 — Confirmation de visite sous accès concurrent (`F3` + `C2`)

```mermaid
sequenceDiagram
    autonumber
    actor Agent
    participant Ctrl as VisiteController / VisiteApiController
    participant Svc as VisiteService
    participant Oracle as Oracle DB
    participant Outbox as OutboxService

    Agent->>Ctrl: POST /visites/{id}/confirmer
    Ctrl->>Svc: traiter(visiteId, CONFIRMEE, null)
    Svc->>Oracle: VisiteRepository.verrouiller(visiteId)
    Svc->>Oracle: AnnonceRepository.verrouillerParId(annonceId)
    Note over Svc,Oracle: Ordre global C2 constant : Bien -> Agent
    Svc->>Oracle: AnnonceRepository.verrouillerBien(bienId) [FOR UPDATE]
    Svc->>Oracle: UtilisateurRepository.findByIdForUpdate(agentId) [FOR UPDATE]
    Svc->>Oracle: Vérifier créneau agent, indisponibilités et conflits CONFIRMEE
    alt Conflit horaire détecté (agent ou bien déjà occupé)
        Svc-->>Ctrl: throw BusinessException (409 Conflict)
    else Créneau libre
        Svc->>Oracle: UPDATE visites SET statut = 'CONFIRMEE'
        Svc->>Outbox: publierTransitionF3("VISITE", visiteId, annonceId, DEMANDEE, CONFIRMEE)
        Outbox->>Oracle: INSERT outbox_events (PENDING)
        Svc-->>Ctrl: VisiteResponse (CONFIRMEE)
    end
```

### S4 — Fin d'intervention technique et synchronisation Outbox Oracle -> MongoDB (`F6`)

```mermaid
sequenceDiagram
    autonumber
    actor Prestataire
    actor Gestionnaire
    participant Ctrl as InterventionController
    participant Svc as InterventionService
    participant Outbox as OutboxService
    participant Oracle as Oracle DB
    participant Worker as OutboxSyncWorker
    participant Proc as OutboxProcessorService
    participant Mongo as MongoDB (rapports_techniques)

    Prestataire->>Ctrl: POST /interventions/{id}/avancer (dateFin, cout, rapport, checklist, pieces)
    Ctrl->>Svc: avancer(...)
    Svc->>Oracle: UPDATE interventions SET statut = 'TERMINEE', cout, date_fin
    Svc->>Outbox: publierRapportTechnique(intervention, prestataireId, INTERVENTION.RAPPORT_SOUMIS, ...)
    Outbox->>Oracle: INSERT outbox_events (statut = 'PENDING', payload JSON)
    Svc-->>Ctrl: InterventionResponse (syncStatut = PENDING)

    loop Cycle planifié (@Scheduled 5s)
        Worker->>Proc: traiterProchain() [@Transactional via proxy Spring]
        Proc->>Oracle: trouverCandidatsAReserverPourTypes + reserverAvecBail (PROCESSING)
        alt Projection MongoDB réussie
            Proc->>Mongo: RapportTechniqueService.projeterDepuisPayload(eventId, payload)
            Proc->>Oracle: UPDATE outbox_events SET statut = 'DONE'
        else MongoDB indisponible
            Proc->>Oracle: tentatives + 1, délai croissant 30s*n (PENDING ou FAILED si 5 échecs)
        end
    end

    opt Si statut = FAILED
        Gestionnaire->>Ctrl: POST /interventions/{id}/relancer-rapport
        Ctrl->>Svc: relancerSynchronisationRapport(id, email)
        Svc->>Outbox: relancer("INTERVENTION", id) -> PENDING (tentatives = 0)
    end
```
