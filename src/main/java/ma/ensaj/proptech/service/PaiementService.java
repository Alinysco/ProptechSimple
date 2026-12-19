package ma.ensaj.proptech.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.PaiementCreateRequest;
import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.dto.response.EcheanceResponse;
import ma.ensaj.proptech.dto.response.PaiementResponse;
import ma.ensaj.proptech.dto.response.PaymentCallbackResponse;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.JournalAudit;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.Paiement;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.ContratRepository;
import ma.ensaj.proptech.repository.jpa.EcheanceRepository;
import ma.ensaj.proptech.repository.jpa.JournalAuditRepository;
import ma.ensaj.proptech.repository.jpa.PaiementRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

/**
 * Service métier F5 — Suivi des échéances, déclaration/confirmation des paiements (règle C3)
 * et traitement idempotent des callbacks prestataires (règle S3).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaiementService {

    private final EcheanceRepository echeanceRepository;
    private final PaiementRepository paiementRepository;
    private final ContratRepository contratRepository;
    private final JournalAuditRepository journalAuditRepository;
    private final UtilisateurCourant utilisateurCourant;
    private final OutboxService outboxService;

    public Page<EcheanceResponse> listerEcheances(Long contratId, Pageable pageable) {
        Utilisateur courant = utilisateurCourant.get();
        String role = courant.getRole().getNom();

        Long locataireId = null;
        Long proprietaireId = null;
        if ("LOCATAIRE".equals(role)) {
            locataireId = courant.getId();
        } else if ("PROPRIETAIRE".equals(role)) {
            proprietaireId = courant.getId();
        } else if (!"GESTIONNAIRE".equals(role)) {
            throw new AccessDeniedException("Accès aux échéances non autorisé pour ce rôle.");
        }

        LocalDate aujourdHui = LocalDate.now();
        return echeanceRepository
            .findPourConsultation(contratId, locataireId, proprietaireId, pageable)
            .map(e -> toEcheanceResponse(e, aujourdHui));
    }

    public List<EcheanceResponse> listerParContrat(Long contratId) {
        Utilisateur courant = utilisateurCourant.get();
        Contrat contrat = contratRepository.findById(contratId)
            .orElseThrow(() -> new ResourceNotFoundException("Contrat introuvable : " + contratId));
        verifierDroitLecture(contrat, courant);

        LocalDate aujourdHui = LocalDate.now();
        List<EcheanceResponse> resultats = new ArrayList<>();
        for (Echeance e : echeanceRepository.findByContrat_IdOrderByPeriodeAsc(contratId)) {
            resultats.add(toEcheanceResponse(e, aujourdHui));
        }
        return resultats;
    }

    public EcheanceResponse trouverEcheanceParId(Long echeanceId) {
        Utilisateur courant = utilisateurCourant.get();
        Echeance echeance = echeanceRepository.findById(echeanceId)
            .orElseThrow(() -> new ResourceNotFoundException("Échéance introuvable : " + echeanceId));
        verifierDroitLecture(echeance.getContrat(), courant);
        return toEcheanceResponse(echeance, LocalDate.now());
    }

    @Transactional
    public PaiementResponse declarerPaiement(Long echeanceId, PaiementCreateRequest request) {
        utilisateurCourant.verifierGestionnaire();

        // Règle C3 : verrouiller l'échéance avant de contrôler le solde.
        Echeance echeance = verrouillerEcheance(echeanceId);

        String referenceExterne = normaliser(request.referenceExterne());
        if (referenceExterne != null && paiementRepository.existsByReferenceExterne(referenceExterne)) {
            throw BusinessException.conflict("Un paiement avec la référence externe '" + referenceExterne + "' existe déjà.");
        }

        BigDecimal montant = request.montant().setScale(2, RoundingMode.HALF_UP);
        validerMontantSelonSolde(montant, calculerSoldeRestant(echeance));

        Paiement paiement = new Paiement();
        paiement.setEcheance(echeance);
        paiement.setMontant(montant);
        paiement.setStatut(StatutPaiement.DECLARE);
        paiement.setReferenceExterne(referenceExterne);
        paiement.setModePaiement(normaliser(request.modePaiement()));
        paiement.setMotif(normaliser(request.motif()));
        paiement = paiementRepository.save(paiement);

        publierOutbox("PAIEMENT_DECLARE", paiement);
        return toPaiementResponse(paiement);
    }

    @Transactional
    public PaiementResponse confirmerPaiement(Long paiementId) {
        Utilisateur gestionnaire = utilisateurCourant.verifierGestionnaire();

        Paiement initial = paiementRepository.findById(paiementId)
            .orElseThrow(() -> new ResourceNotFoundException("Paiement introuvable : " + paiementId));

        // Ordre global constant (C3) : verrouiller l'échéance AVANT le paiement.
        Echeance echeance = verrouillerEcheance(initial.getEcheance().getId());
        Paiement paiement = paiementRepository.findByIdForUpdate(paiementId)
            .orElseThrow(() -> new ResourceNotFoundException("Paiement introuvable : " + paiementId));

        if (paiement.getStatut() == StatutPaiement.CONFIRME) {
            return toPaiementResponse(paiement);
        }
        if (paiement.getStatut() == StatutPaiement.REFUSE) {
            throw BusinessException.conflict("Impossible de confirmer un paiement déjà refusé.");
        }

        validerMontantSelonSolde(paiement.getMontant(), calculerSoldeRestant(echeance));

        paiement.setStatut(StatutPaiement.CONFIRME);
        paiement.setDateConfirmation(LocalDateTime.now(ZoneOffset.UTC));
        paiement = paiementRepository.save(paiement);

        JournalAudit audit = new JournalAudit();
        audit.setContrat(echeance.getContrat());
        audit.setAuteur(gestionnaire);
        audit.setAction("CONFIRMATION_PAIEMENT");
        audit.setDetails("Paiement #" + paiement.getId() + " de " + paiement.getMontant()
            + " confirmé sur l'échéance " + echeance.getPeriode() + ".");
        journalAuditRepository.save(audit);

        publierOutbox("PAIEMENT_CONFIRME", paiement);
        return toPaiementResponse(paiement);
    }

    @Transactional
    public PaiementResponse refuserPaiement(Long paiementId, String motif) {
        utilisateurCourant.verifierGestionnaire();

        Paiement initial = paiementRepository.findById(paiementId)
            .orElseThrow(() -> new ResourceNotFoundException("Paiement introuvable : " + paiementId));

        verrouillerEcheance(initial.getEcheance().getId());
        Paiement paiement = paiementRepository.findByIdForUpdate(paiementId)
            .orElseThrow(() -> new ResourceNotFoundException("Paiement introuvable : " + paiementId));

        if (paiement.getStatut() == StatutPaiement.CONFIRME) {
            throw BusinessException.conflict("Impossible de refuser un paiement déjà confirmé.");
        }
        if (paiement.getStatut() == StatutPaiement.REFUSE) {
            return toPaiementResponse(paiement);
        }

        paiement.setStatut(StatutPaiement.REFUSE);
        String motifNettoye = normaliser(motif);
        if (motifNettoye != null) {
            paiement.setMotif(motifNettoye);
        }
        paiement = paiementRepository.save(paiement);

        publierOutbox("PAIEMENT_REFUSE", paiement);
        return toPaiementResponse(paiement);
    }

    /** Traitement d'un callback authentifié du simulateur de paiement (règles C3 + S3). */
    @Transactional
    public PaymentCallbackResponse traiterCallback(PaymentCallbackRequest request) {
        if (request.statut() != StatutPaiement.CONFIRME && request.statut() != StatutPaiement.REFUSE) {
            throw BusinessException.conflict("Un callback ne peut transmettre que le statut CONFIRME ou REFUSE.");
        }

        Echeance echeance = verrouillerEcheance(request.echeanceId());
        String referenceExterne = request.referenceExterne().trim();
        BigDecimal montantRecu = request.montant().setScale(2, RoundingMode.HALF_UP);
        String motif = normaliser(request.motif());

        Paiement existant = paiementRepository.findByReferenceExterne(referenceExterne).orElse(null);

        if (existant != null) {
            if (!existant.getEcheance().getId().equals(echeance.getId())) {
                throw BusinessException.conflict("La référence externe '" + referenceExterne + "' appartient à une autre échéance.");
            }
            if (existant.getMontant().compareTo(montantRecu) != 0) {
                throw BusinessException.conflict("Montant du callback différent du paiement enregistré.");
            }
            if (existant.getStatut() == request.statut()) {
                return new PaymentCallbackResponse(referenceExterne, existant.getStatut(), true, "Notification déjà traitée.");
            }
            if (existant.getStatut() != StatutPaiement.DECLARE) {
                throw BusinessException.conflict("Transition incohérente : " + existant.getStatut() + " -> " + request.statut() + ".");
            }

            if (request.statut() == StatutPaiement.CONFIRME) {
                validerMontantSelonSolde(montantRecu, calculerSoldeRestant(echeance));
                existant.setDateConfirmation(LocalDateTime.now(ZoneOffset.UTC));
            }
            existant.setStatut(request.statut());
            if (motif != null) {
                existant.setMotif(motif);
            }
            paiementRepository.save(existant);
            publierOutbox(request.statut() == StatutPaiement.CONFIRME ? "PAIEMENT_CONFIRME" : "PAIEMENT_REFUSE", existant);
            return new PaymentCallbackResponse(referenceExterne, existant.getStatut(), false, "Paiement mis à jour via callback.");
        }

        if (request.statut() == StatutPaiement.CONFIRME) {
            validerMontantSelonSolde(montantRecu, calculerSoldeRestant(echeance));
        }

        Paiement nouveau = new Paiement();
        nouveau.setEcheance(echeance);
        nouveau.setMontant(montantRecu);
        nouveau.setStatut(request.statut());
        nouveau.setReferenceExterne(referenceExterne);
        nouveau.setModePaiement("SIMULATEUR");
        nouveau.setMotif(motif);
        if (request.statut() == StatutPaiement.CONFIRME) {
            nouveau.setDateConfirmation(LocalDateTime.now(ZoneOffset.UTC));
        }
        nouveau = paiementRepository.save(nouveau);

        publierOutbox(request.statut() == StatutPaiement.CONFIRME ? "PAIEMENT_CONFIRME" : "PAIEMENT_REFUSE", nouveau);
        String msg = (request.statut() == StatutPaiement.CONFIRME) ? "Paiement confirmé." : "Paiement refusé enregistré.";
        return new PaymentCallbackResponse(referenceExterne, nouveau.getStatut(), false, msg);
    }

    // ==================== Calculs financiers simples (solde, retard) ====================

    public static BigDecimal calculerTotalConfirme(List<Paiement> paiements) {
        BigDecimal total = BigDecimal.ZERO;
        if (paiements != null) {
            for (Paiement p : paiements) {
                if (p.getStatut() == StatutPaiement.CONFIRME && p.getMontant() != null) {
                    total = total.add(p.getMontant());
                }
            }
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal calculerSoldeRestant(BigDecimal montantEcheance, List<Paiement> paiements) {
        BigDecimal solde = montantEcheance.subtract(calculerTotalConfirme(paiements));
        if (solde.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return solde.setScale(2, RoundingMode.HALF_UP);
    }

    public static boolean estEnRetard(LocalDate dateLimite, BigDecimal montantEcheance, List<Paiement> paiements, LocalDate aujourdhui) {
        return aujourdhui.isAfter(dateLimite)
            && calculerSoldeRestant(montantEcheance, paiements).compareTo(BigDecimal.ZERO) > 0;
    }

    private BigDecimal calculerSoldeRestant(Echeance echeance) {
        List<Paiement> paiements = paiementRepository.findByEcheance_IdOrderByDateVersementAsc(echeance.getId());
        return calculerSoldeRestant(echeance.getMontant(), paiements);
    }

    private void validerMontantSelonSolde(BigDecimal montant, BigDecimal soldeRestant) {
        if (montant == null || montant.compareTo(BigDecimal.ZERO) <= 0) {
            throw BusinessException.conflict("Le montant du paiement doit être strictement positif.");
        }
        if (soldeRestant.compareTo(BigDecimal.ZERO) <= 0) {
            throw BusinessException.conflict("Cette échéance est déjà intégralement soldée.");
        }
        if (montant.compareTo(soldeRestant) > 0) {
            throw BusinessException.conflict(
                "Le montant du paiement (" + montant + ") dépasse le solde restant (" + soldeRestant + ")."
            );
        }
    }

    private EcheanceResponse toEcheanceResponse(Echeance echeance, LocalDate aujourdhui) {
        List<Paiement> paiements = paiementRepository.findByEcheance_IdOrderByDateVersementAsc(echeance.getId());
        BigDecimal totalConfirme = calculerTotalConfirme(paiements);
        BigDecimal soldeRestant = calculerSoldeRestant(echeance.getMontant(), paiements);
        boolean enRetard = estEnRetard(echeance.getDateLimite(), echeance.getMontant(), paiements, aujourdhui);

        List<PaiementResponse> paiementsDto = new ArrayList<>();
        for (Paiement p : paiements) {
            paiementsDto.add(toPaiementResponse(p));
        }

        boolean soldee = soldeRestant.compareTo(BigDecimal.ZERO) == 0;
        return new EcheanceResponse(
            echeance.getId(),
            echeance.getContrat().getId(),
            echeance.getContrat().getReference(),
            echeance.getPeriode(),
            echeance.getMontant().setScale(2, RoundingMode.HALF_UP),
            echeance.getDateLimite(),
            totalConfirme,
            soldeRestant,
            soldee,
            enRetard,
            paiementsDto
        );
    }

    private PaiementResponse toPaiementResponse(Paiement p) {
        return new PaiementResponse(
            p.getId(),
            p.getEcheance().getId(),
            p.getMontant(),
            p.getStatut(),
            p.getReferenceExterne(),
            p.getModePaiement(),
            p.getMotif(),
            p.getDateVersement(),
            p.getDateConfirmation()
        );
    }

    private Echeance verrouillerEcheance(Long echeanceId) {
        return echeanceRepository.findByIdForUpdate(echeanceId)
            .orElseThrow(() -> new ResourceNotFoundException("Échéance introuvable : " + echeanceId));
    }

    private void verifierDroitLecture(Contrat contrat, Utilisateur courant) {
        String role = courant.getRole().getNom();
        if ("GESTIONNAIRE".equals(role)) {
            return;
        }
        if ("LOCATAIRE".equals(role) && contrat.getLocataire().getId().equals(courant.getId())) {
            return;
        }
        if ("PROPRIETAIRE".equals(role) && contrat.getBien().getProprietaire().getId().equals(courant.getId())) {
            return;
        }
        throw new AccessDeniedException("Vous n'êtes pas autorisé à consulter cette échéance.");
    }

    private void publierOutbox(String eventType, Paiement paiement) {
        outboxService.publier(
            eventType,
            OutboxEvent.AGREGAT_PAIEMENT,
            paiement.getId(),
            Map.of(
                "paiementId", paiement.getId(),
                "echeanceId", paiement.getEcheance().getId(),
                "montant", paiement.getMontant().toPlainString(),
                "statut", paiement.getStatut().name()
            )
        );
    }

    private String normaliser(String valeur) {
        return (valeur == null || valeur.isBlank()) ? null : valeur.trim();
    }
}
