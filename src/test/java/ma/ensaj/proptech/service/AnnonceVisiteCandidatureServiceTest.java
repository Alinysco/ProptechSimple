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
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.dto.request.CreneauAgentFormulaire;
import ma.ensaj.proptech.dto.request.DecisionCandidature;
import ma.ensaj.proptech.dto.request.DepotCandidature;
import ma.ensaj.proptech.dto.response.AnnonceResponse;
import ma.ensaj.proptech.dto.response.DossierResponse;
import ma.ensaj.proptech.dto.response.VisiteResponse;
import ma.ensaj.proptech.entity.Annonce;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Candidature;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.StatutAnnonce;
import ma.ensaj.proptech.entity.StatutCandidature;
import ma.ensaj.proptech.entity.StatutVisite;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.entity.Visite;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.repository.jpa.AffectationAgentBienRepository;
import ma.ensaj.proptech.repository.jpa.AnnonceRepository;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.CandidatureRepository;
import ma.ensaj.proptech.repository.jpa.CreneauAgentRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.repository.jpa.VisiteRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

/** Tests F2 & F3 — Publication d'annonces, créneaux agent, visites (C2) et candidatures. */
class AnnonceVisiteCandidatureServiceTest {

    @Test
    void publierAnnoncePasseEnPublieeEtRefuseSiDejaPubliee() {
        UtilisateurCourant courant = mock(UtilisateurCourant.class);
        BienRepository bienRepo = mock(BienRepository.class);
        AffectationAgentBienRepository affRepo = mock(AffectationAgentBienRepository.class);
        AnnonceRepository annonceRepo = mock(AnnonceRepository.class);

        AnnonceService service = new AnnonceService(courant, bienRepo, affRepo, annonceRepo);

        Utilisateur agent = user(3L, "agent@test.ma", "AGENT");
        Bien bien = bienActif(10L, user(2L, "prop@test.ma", "PROPRIETAIRE"));

        Annonce annonce = new Annonce();
        annonce.setId(50L);
        annonce.setBien(bien);
        annonce.setAgent(agent);
        annonce.setTitre("Bel appartement lumineux");
        annonce.setConditions("Caution 1 mois");
        annonce.setLoyer(new BigDecimal("4000.00"));
        annonce.setCharges(new BigDecimal("300.00"));
        annonce.setDateDisponibilite(LocalDate.now().plusDays(10));
        annonce.setStatut(StatutAnnonce.BROUILLON);

        when(courant.exigerAgent()).thenReturn(agent);
        when(annonceRepo.verrouillerAnnonce(50L, 3L)).thenReturn(Optional.of(annonce));
        when(affRepo.existsByBien_IdAndAgent_IdAndActifTrue(10L, 3L)).thenReturn(true);
        when(annonceRepo.verrouillerBien(10L)).thenReturn(Optional.of(bien));
        when(annonceRepo.compterIndisponibilites(eq(10L), any())).thenReturn(0L);
        when(annonceRepo.existsByBien_IdAndStatut(10L, StatutAnnonce.PUBLIEE)).thenReturn(false);

        AnnonceResponse response = service.publier(50L);
        assertEquals(StatutAnnonce.PUBLIEE, response.statut());
        assertEquals(6, response.completude());

        // Une annonce déjà publiée ne peut pas être republiée.
        assertThrows(BusinessException.class, () -> service.publier(50L));
    }

    @Test
    void creneauAgentRefuseChevauchement() {
        CreneauAgentRepository creneauRepo = mock(CreneauAgentRepository.class);
        UtilisateurRepository userRepo = mock(UtilisateurRepository.class);
        UtilisateurCourant courant = mock(UtilisateurCourant.class);

        CreneauAgentService service = new CreneauAgentService(creneauRepo, userRepo, courant);
        Utilisateur agent = user(3L, "agent@test.ma", "AGENT");

        when(courant.exigerAgent()).thenReturn(agent);
        when(userRepo.findByIdForUpdate(3L)).thenReturn(Optional.of(agent));
        when(creneauRepo.existsByAgent_IdAndDebutLessThanAndFinGreaterThan(eq(3L), any(), any())).thenReturn(true);

        CreneauAgentFormulaire form = new CreneauAgentFormulaire();
        form.setDebut(LocalDateTime.now().plusDays(2).withHour(10).withMinute(0));
        form.setFin(LocalDateTime.now().plusDays(2).withHour(12).withMinute(0));

        assertThrows(BusinessException.class, () -> service.creer(form));
    }

    @Test
    void confirmerVisiteVerrouilleC2EtPublieEvenementOutbox() {
        VisiteRepository visiteRepo = mock(VisiteRepository.class);
        UtilisateurCourant courant = mock(UtilisateurCourant.class);
        AnnonceRepository annonceRepo = mock(AnnonceRepository.class);
        UtilisateurRepository userRepo = mock(UtilisateurRepository.class);
        AffectationAgentBienRepository affRepo = mock(AffectationAgentBienRepository.class);
        CreneauAgentRepository creneauRepo = mock(CreneauAgentRepository.class);
        OutboxService outbox = mock(OutboxService.class);

        VisiteService service = new VisiteService(visiteRepo, courant, annonceRepo, userRepo, affRepo, creneauRepo, outbox);

        Utilisateur agent = user(3L, "agent@test.ma", "AGENT");
        Utilisateur candidat = user(4L, "candidat@test.ma", "CANDIDAT");
        Bien bien = bienActif(10L, user(2L, "prop@test.ma", "PROPRIETAIRE"));

        Annonce annonce = new Annonce();
        annonce.setId(50L);
        annonce.setBien(bien);
        annonce.setAgent(agent);
        annonce.setTitre("Appartement");
        annonce.setStatut(StatutAnnonce.PUBLIEE);
        annonce.setDateDisponibilite(LocalDate.now().plusDays(5));

        Visite visite = new Visite();
        visite.setId(80L);
        visite.setAnnonce(annonce);
        visite.setAgent(agent);
        visite.setCandidat(candidat);
        visite.setDebut(LocalDateTime.now().plusDays(3).withHour(10).withMinute(0));
        visite.setFin(LocalDateTime.now().plusDays(3).withHour(11).withMinute(0));
        visite.setStatut(StatutVisite.DEMANDEE);

        when(courant.exigerParticipantVisites()).thenReturn(agent);
        when(visiteRepo.verrouiller(80L)).thenReturn(Optional.of(visite));
        when(annonceRepo.verrouillerParId(50L)).thenReturn(Optional.of(annonce));
        when(annonceRepo.verrouillerBien(10L)).thenReturn(Optional.of(bien));
        when(userRepo.findByIdForUpdate(3L)).thenReturn(Optional.of(agent));
        when(affRepo.existsByBien_IdAndAgent_IdAndActifTrue(10L, 3L)).thenReturn(true);
        when(annonceRepo.compterIndisponibilites(eq(10L), any())).thenReturn(0L);
        when(creneauRepo.existsByAgent_IdAndDebutLessThanEqualAndFinGreaterThanEqual(eq(3L), any(), any())).thenReturn(true);
        when(visiteRepo.compterIndisponibilites(eq(10L), any(), any())).thenReturn(0L);
        when(visiteRepo.compterConflits(eq(3L), eq(10L), any(), any())).thenReturn(0L);

        VisiteResponse res = service.traiter(80L, StatutVisite.CONFIRMEE, null);
        assertEquals(StatutVisite.CONFIRMEE, res.statut());
        verify(outbox).publierTransitionF3(OutboxEvent.AGREGAT_VISITE, 80L, 50L, StatutVisite.DEMANDEE, StatutVisite.CONFIRMEE);
    }

    @Test
    void candidatureSuitLeWorkflowSoumiseEnEtudeAcceptee() {
        CandidatureRepository candRepo = mock(CandidatureRepository.class);
        AnnonceRepository annonceRepo = mock(AnnonceRepository.class);
        AffectationAgentBienRepository affRepo = mock(AffectationAgentBienRepository.class);
        UtilisateurCourant courant = mock(UtilisateurCourant.class);
        OutboxService outbox = mock(OutboxService.class);

        CandidatureService service = new CandidatureService(candRepo, annonceRepo, affRepo, courant, outbox);

        Utilisateur agent = user(3L, "agent@test.ma", "AGENT");
        Utilisateur candidat = user(4L, "candidat@test.ma", "CANDIDAT");
        Bien bien = bienActif(10L, user(2L, "prop@test.ma", "PROPRIETAIRE"));

        Annonce annonce = new Annonce();
        annonce.setId(50L);
        annonce.setBien(bien);
        annonce.setAgent(agent);
        annonce.setTitre("Studio centre");
        annonce.setStatut(StatutAnnonce.PUBLIEE);
        annonce.setDateDisponibilite(LocalDate.now().plusDays(1));

        when(courant.exigerCandidat()).thenReturn(candidat);
        when(annonceRepo.verrouillerParId(50L)).thenReturn(Optional.of(annonce));
        when(annonceRepo.verrouillerBien(10L)).thenReturn(Optional.of(bien));
        when(annonceRepo.compterIndisponibilites(eq(10L), any())).thenReturn(0L);
        when(affRepo.existsByBien_IdAndAgent_IdAndActifTrue(10L, 3L)).thenReturn(true);
        when(candRepo.existsByAnnonce_IdAndCandidat_Id(50L, 4L)).thenReturn(false);
        when(candRepo.save(any(Candidature.class))).thenAnswer(inv -> {
            Candidature c = inv.getArgument(0);
            c.setId(77L);
            return c;
        });

        DossierResponse depose = service.deposer(new DepotCandidature(50L, "Dossier complet"));
        assertEquals(StatutCandidature.SOUMISE, depose.statut());

        Candidature c = new Candidature();
        c.setId(77L);
        c.setAnnonce(annonce);
        c.setCandidat(candidat);
        c.setStatut(StatutCandidature.SOUMISE);
        c.setDateDepot(LocalDateTime.now());

        when(courant.exigerAgent()).thenReturn(agent);
        when(courant.exigerParticipantVisites()).thenReturn(agent);
        when(candRepo.verrouiller(77L)).thenReturn(Optional.of(c));

        DossierResponse enEtude = service.decider(77L, new DecisionCandidature(StatutCandidature.EN_ETUDE, "En cours"));
        assertEquals(StatutCandidature.EN_ETUDE, enEtude.statut());
        verify(outbox).publierTransitionF3(OutboxEvent.AGREGAT_CANDIDATURE, 77L, 50L, StatutCandidature.SOUMISE, StatutCandidature.EN_ETUDE);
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

    private Bien bienActif(Long id, Utilisateur proprietaire) {
        Bien b = new Bien();
        b.setId(id);
        b.setReference("BIEN-" + id);
        b.setAdresse("10 rue Rabat");
        b.setVille("El Jadida");
        b.setType("APPARTEMENT");
        b.setSurface(new BigDecimal("65.00"));
        b.setProprietaire(proprietaire);
        b.setActif(true);
        return b;
    }
}
