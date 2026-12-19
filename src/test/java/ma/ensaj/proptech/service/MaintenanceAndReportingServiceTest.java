package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.dto.response.IncidentResponse;
import ma.ensaj.proptech.dto.response.IndicateursResponse;
import ma.ensaj.proptech.dto.response.InterventionResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.entity.Intervention;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.Paiement;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.ContratRepository;
import ma.ensaj.proptech.repository.jpa.CorrectionInterventionRepository;
import ma.ensaj.proptech.repository.jpa.EcheanceRepository;
import ma.ensaj.proptech.repository.jpa.IncidentRepository;
import ma.ensaj.proptech.repository.jpa.InterventionRepository;
import ma.ensaj.proptech.repository.jpa.PaiementRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.repository.jpa.VersionContratRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

/** Tests F6 & F7 — Incidents, interventions, correction tracée et indicateurs de reporting. */
class MaintenanceAndReportingServiceTest {

    @Test
    void locataireSignaleIncidentSurBienAvecContratActif() {
        IncidentRepository incidentRepo = mock(IncidentRepository.class);
        BienRepository bienRepo = mock(BienRepository.class);
        ContratRepository contratRepo = mock(ContratRepository.class);
        InterventionRepository intervRepo = mock(InterventionRepository.class);
        UtilisateurCourant courant = mock(UtilisateurCourant.class);

        IncidentService service = new IncidentService(incidentRepo, bienRepo, contratRepo, intervRepo, courant);

        Utilisateur locataire = user(4L, "loc@test.ma", "LOCATAIRE");
        Bien bien = bien(10L, "BIEN-10");

        when(courant.exigerRolePourEmail("loc@test.ma", "LOCATAIRE")).thenReturn(locataire);
        when(bienRepo.findById(10L)).thenReturn(Optional.of(bien));
        when(contratRepo.existsByLocataire_IdAndBien_IdAndStatut(4L, 10L, StatutContrat.ACTIF)).thenReturn(true);
        when(incidentRepo.save(any(Incident.class))).thenAnswer(inv -> {
            Incident i = inv.getArgument(0);
            i.setId(55L);
            return i;
        });

        IncidentResponse res = service.signaler("loc@test.ma", 10L, "Fuite d'eau cuisine", "PLOMBERIE", "URGENTE");
        assertEquals(55L, res.id());
        assertEquals(Incident.OUVERT, res.statut());
        assertEquals("PLOMBERIE", res.categorie());
    }

    @Test
    void interventionClotureeInterditModificationDirecteMaisAutoriseCorrectionTracee() {
        InterventionRepository intervRepo = mock(InterventionRepository.class);
        IncidentRepository incidentRepo = mock(IncidentRepository.class);
        CorrectionInterventionRepository corrRepo = mock(CorrectionInterventionRepository.class);
        UtilisateurRepository userRepo = mock(UtilisateurRepository.class);
        UtilisateurCourant courant = mock(UtilisateurCourant.class);
        OutboxService outbox = mock(OutboxService.class);
        RapportTechniqueService rapportSvc = mock(RapportTechniqueService.class);

        InterventionService service = new InterventionService(
            intervRepo, incidentRepo, corrRepo, userRepo, courant, outbox, rapportSvc
        );

        Utilisateur gest = user(1L, "gest@test.ma", "GESTIONNAIRE");
        Utilisateur prest = user(5L, "prest@test.ma", "PRESTATAIRE");
        Incident inc = new Incident();
        inc.setId(55L);
        inc.setCategorie("PLOMBERIE");
        inc.setStatut(Incident.RESOLU);

        Intervention interv = new Intervention();
        interv.setId(70L);
        interv.setIncident(inc);
        interv.setPrestataire(prest);
        interv.setDateDebut(LocalDate.of(2026, 4, 1));
        interv.setDateFin(LocalDate.of(2026, 4, 2));
        interv.setCout(new BigDecimal("450.00"));
        interv.setStatut(Intervention.CLOTUREE);

        when(intervRepo.findById(70L)).thenReturn(Optional.of(interv));
        when(courant.exigerRolePourEmail("prest@test.ma", "PRESTATAIRE")).thenReturn(prest);
        when(courant.exigerRolePourEmail("gest@test.ma", "GESTIONNAIRE")).thenReturn(gest);
        when(rapportSvc.dernierRapport(70L)).thenReturn(Optional.empty());
        when(outbox.dernierEvenement(OutboxEvent.AGREGAT_INTERVENTION, 70L)).thenReturn(Optional.empty());

        // Modification directe interdite sur intervention clôturée
        assertThrows(
            BusinessException.class,
            () -> service.avancer(70L, "prest@test.ma", null, LocalDate.of(2026, 4, 3), "Modif", new BigDecimal("500"), null, null, null)
        );

        // Correction tracée par le gestionnaire autorisée
        InterventionResponse corrige = service.corriger(
            70L, "gest@test.ma", "Erreur de saisie facture", null, null, null, new BigDecimal("520.00"), null, null, null
        );
        assertEquals(new BigDecimal("520.00"), corrige.cout());
        verify(corrRepo).save(any());
    }

    @Test
    void reportingCalculeLoyersConfirmesImpayesOccupationEtResultatNet() {
        ReportingService service = new ReportingService(
            mock(UtilisateurCourant.class),
            mock(BienRepository.class),
            mock(EcheanceRepository.class),
            mock(PaiementRepository.class),
            mock(VersionContratRepository.class),
            mock(InterventionRepository.class)
        );

        Bien b1 = bien(1L, "BIEN-1");
        Bien b2 = bien(2L, "BIEN-2");
        Contrat c = new Contrat();
        c.setId(10L);
        c.setBien(b1);

        Echeance e1 = new Echeance();
        e1.setId(101L);
        e1.setContrat(c);
        e1.setPeriode("2026-01");
        e1.setMontant(new BigDecimal("4000.00"));
        e1.setDateLimite(LocalDate.of(2026, 1, 5));

        Echeance e2 = new Echeance();
        e2.setId(102L);
        e2.setContrat(c);
        e2.setPeriode("2026-02");
        e2.setMontant(new BigDecimal("4000.00"));
        e2.setDateLimite(LocalDate.of(2026, 2, 5));

        Paiement pConfirme = new Paiement();
        pConfirme.setEcheance(e1);
        pConfirme.setMontant(new BigDecimal("4000.00"));
        pConfirme.setStatut(StatutPaiement.CONFIRME);

        Paiement pDeclare = new Paiement();
        pDeclare.setEcheance(e2);
        pDeclare.setMontant(new BigDecimal("4000.00"));
        pDeclare.setStatut(StatutPaiement.DECLARE);

        Incident inc = new Incident();
        inc.setBien(b1);
        Intervention inter = new Intervention();
        inter.setIncident(inc);
        inter.setStatut(Intervention.CLOTUREE);
        inter.setDateFin(LocalDate.of(2026, 2, 10));
        inter.setCout(new BigDecimal("500.00"));

        IndicateursResponse ind = service.calculerIndicateurs(
            List.of(b1, b2),
            List.of(e1, e2),
            List.of(pConfirme, pDeclare),
            Set.of(1L),
            List.of(inter),
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31),
            LocalDate.of(2026, 3, 1)
        );

        assertEquals(new BigDecimal("8000.00"), ind.loyersAttendus());
        assertEquals(new BigDecimal("4000.00"), ind.revenusConfirmes()); // le paiement DECLARE ne compte pas
        assertEquals(new BigDecimal("4000.00"), ind.impayes());
        assertEquals(1L, ind.echeancesEnRetard());
        assertEquals(new BigDecimal("500.00"), ind.coutInterventions());
        assertEquals(new BigDecimal("3500.00"), ind.resultatNet());
        assertEquals(50, ind.tauxOccupationPct());
        assertEquals(50, ind.tauxVacancePct());
    }

    private Utilisateur user(Long id, String email, String roleNom) {
        Role role = new Role();
        role.setNom(roleNom);
        Utilisateur u = new Utilisateur();
        u.setId(id);
        u.setEmail(email);
        u.setActif(true);
        u.setRole(role);
        return u;
    }

    private Bien bien(Long id, String ref) {
        Bien b = new Bien();
        b.setId(id);
        b.setReference(ref);
        b.setAdresse("10 rue Test");
        b.setActif(true);
        return b;
    }
}
