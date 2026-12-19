package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.dto.response.PaymentCallbackResponse;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.Paiement;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.repository.jpa.ContratRepository;
import ma.ensaj.proptech.repository.jpa.EcheanceRepository;
import ma.ensaj.proptech.repository.jpa.JournalAuditRepository;
import ma.ensaj.proptech.repository.jpa.PaiementRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

/** Tests F5 & S3 — Solde, retard, paiements partiels, anti-surpaiement C3 et idempotence callback. */
class PaiementServiceTest {

    private EcheanceRepository echeanceRepository;
    private PaiementRepository paiementRepository;
    private ContratRepository contratRepository;
    private JournalAuditRepository auditRepository;
    private UtilisateurCourant utilisateurCourant;
    private OutboxService outboxService;
    private PaiementService paiementService;

    @BeforeEach
    void setUp() {
        echeanceRepository = mock(EcheanceRepository.class);
        paiementRepository = mock(PaiementRepository.class);
        contratRepository = mock(ContratRepository.class);
        auditRepository = mock(JournalAuditRepository.class);
        utilisateurCourant = mock(UtilisateurCourant.class);
        outboxService = mock(OutboxService.class);

        paiementService = new PaiementService(
            echeanceRepository, paiementRepository, contratRepository,
            auditRepository, utilisateurCourant, outboxService
        );
    }

    @Test
    void paiementDeclareNeReduitPasLeSoldeEtRetardEstDetecte() {
        Paiement declare = new Paiement();
        declare.setMontant(new BigDecimal("2000.00"));
        declare.setStatut(StatutPaiement.DECLARE);

        Paiement confirme = new Paiement();
        confirme.setMontant(new BigDecimal("1500.00"));
        confirme.setStatut(StatutPaiement.CONFIRME);

        List<Paiement> liste = List.of(declare, confirme);
        BigDecimal totalConfirme = PaiementService.calculerTotalConfirme(liste);
        BigDecimal solde = PaiementService.calculerSoldeRestant(new BigDecimal("4500.00"), liste);

        assertEquals(new BigDecimal("1500.00"), totalConfirme);
        assertEquals(new BigDecimal("3000.00"), solde);
        assertTrue(PaiementService.estEnRetard(LocalDate.of(2026, 3, 5), new BigDecimal("4500.00"), liste, LocalDate.of(2026, 3, 6)));
        assertFalse(PaiementService.estEnRetard(LocalDate.of(2026, 3, 5), new BigDecimal("4500.00"), liste, LocalDate.of(2026, 3, 5)));
    }

    @Test
    void confirmerPaiementRejetteSurpaiementC3() {
        Role role = new Role();
        role.setNom("GESTIONNAIRE");
        Utilisateur gest = new Utilisateur();
        gest.setId(1L);
        gest.setRole(role);

        Echeance echeance = echeance(50L, new BigDecimal("4800.00"));
        Paiement dejaConfirme = paiement(1L, echeance, new BigDecimal("3000.00"), StatutPaiement.CONFIRME, "EXT-1");
        Paiement aConfirmer = paiement(2L, echeance, new BigDecimal("2500.00"), StatutPaiement.DECLARE, "EXT-2");

        when(utilisateurCourant.verifierGestionnaire()).thenReturn(gest);
        when(paiementRepository.findById(2L)).thenReturn(Optional.of(aConfirmer));
        when(echeanceRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(echeance));
        when(paiementRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(aConfirmer));
        when(paiementRepository.findByEcheance_IdOrderByDateVersementAsc(50L)).thenReturn(List.of(dejaConfirme, aConfirmer));

        assertThrows(BusinessException.class, () -> paiementService.confirmerPaiement(2L));
    }

    @Test
    void callbackEstIdempotentEtRejetteMontantIncoherent() {
        Echeance echeance = echeance(50L, new BigDecimal("4800.00"));
        when(echeanceRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(echeance));
        when(paiementRepository.findByEcheance_IdOrderByDateVersementAsc(50L)).thenReturn(List.of());
        when(paiementRepository.findByReferenceExterne("EXT-S3")).thenReturn(Optional.empty());
        when(paiementRepository.save(any(Paiement.class))).thenAnswer(inv -> {
            Paiement p = inv.getArgument(0);
            p.setId(99L);
            return p;
        });

        PaymentCallbackRequest req = new PaymentCallbackRequest(
            "EXT-S3", 50L, new BigDecimal("4800.00"), StatutPaiement.CONFIRME, "OK"
        );
        PaymentCallbackResponse premier = paiementService.traiterCallback(req);
        assertFalse(premier.dejaTraite());
        assertEquals(StatutPaiement.CONFIRME, premier.statut());

        // Rejeu identique -> idempotent (dejaTraite = true)
        Paiement existant = paiement(99L, echeance, new BigDecimal("4800.00"), StatutPaiement.CONFIRME, "EXT-S3");
        when(paiementRepository.findByReferenceExterne("EXT-S3")).thenReturn(Optional.of(existant));

        PaymentCallbackResponse doublon = paiementService.traiterCallback(req);
        assertTrue(doublon.dejaTraite());

        // Même référence avec montant différent -> conflit
        PaymentCallbackRequest montantFaux = new PaymentCallbackRequest(
            "EXT-S3", 50L, new BigDecimal("4900.00"), StatutPaiement.CONFIRME, "Tampered"
        );
        assertThrows(BusinessException.class, () -> paiementService.traiterCallback(montantFaux));
    }

    private Echeance echeance(Long id, BigDecimal montant) {
        Contrat c = new Contrat();
        c.setId(10L);
        c.setReference("CTR-10");
        Echeance e = new Echeance();
        e.setId(id);
        e.setContrat(c);
        e.setPeriode("2026-05");
        e.setMontant(montant);
        e.setDateLimite(LocalDate.of(2026, 5, 5));
        return e;
    }

    private Paiement paiement(Long id, Echeance e, BigDecimal montant, StatutPaiement statut, String ref) {
        Paiement p = new Paiement();
        p.setId(id);
        p.setEcheance(e);
        p.setMontant(montant);
        p.setStatut(statut);
        p.setReferenceExterne(ref);
        return p;
    }
}
