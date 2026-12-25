package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import ma.ensaj.proptech.dto.request.ContratAvenantRequest;
import ma.ensaj.proptech.dto.request.ContratCreateRequest;
import ma.ensaj.proptech.dto.request.OtpVerificationRequest;
import ma.ensaj.proptech.dto.response.ContratResponse;
import ma.ensaj.proptech.entity.Annonce;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Candidature;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.StatutAnnonce;
import ma.ensaj.proptech.entity.StatutCandidature;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutVersionContrat;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.entity.VersionContrat;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.OtpException;
import ma.ensaj.proptech.repository.jpa.AnnonceRepository;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.CandidatureRepository;
import ma.ensaj.proptech.repository.jpa.ContratRepository;
import ma.ensaj.proptech.repository.jpa.EcheanceRepository;
import ma.ensaj.proptech.repository.jpa.JournalAuditRepository;
import ma.ensaj.proptech.repository.jpa.PaiementRepository;
import ma.ensaj.proptech.repository.jpa.RoleRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.repository.jpa.VersionContratRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

/** Tests F4 — Création, signature C1, activation atomique OTP, 12 échéances et avenant versionné. */
class ContratServiceTest {

    private ContratRepository contratRepository;
    private VersionContratRepository versionRepository;
    private EcheanceRepository echeanceRepository;
    private PaiementRepository paiementRepository;
    private JournalAuditRepository auditRepository;
    private BienRepository bienRepository;
    private CandidatureRepository candidatureRepository;
    private AnnonceRepository annonceRepository;
    private UtilisateurRepository utilisateurRepository;
    private RoleRepository roleRepository;
    private OtpService otpService;
    private UtilisateurCourant utilisateurCourant;
    private OutboxService outboxService;
    private ContratService contratService;

    private Utilisateur gestionnaire;
    private Utilisateur locataire;
    private Bien bien;

    @BeforeEach
    void setUp() {
        contratRepository = mock(ContratRepository.class);
        versionRepository = mock(VersionContratRepository.class);
        echeanceRepository = mock(EcheanceRepository.class);
        paiementRepository = mock(PaiementRepository.class);
        auditRepository = mock(JournalAuditRepository.class);
        bienRepository = mock(BienRepository.class);
        candidatureRepository = mock(CandidatureRepository.class);
        annonceRepository = mock(AnnonceRepository.class);
        utilisateurRepository = mock(UtilisateurRepository.class);
        roleRepository = mock(RoleRepository.class);
        otpService = mock(OtpService.class);
        utilisateurCourant = mock(UtilisateurCourant.class);
        outboxService = mock(OutboxService.class);

        contratService = new ContratService(
            contratRepository, versionRepository, echeanceRepository, paiementRepository,
            auditRepository, bienRepository, candidatureRepository, annonceRepository,
            utilisateurRepository, roleRepository, otpService, utilisateurCourant, outboxService
        );

        gestionnaire = user(1L, "gest@test.ma", "GESTIONNAIRE");
        locataire = user(2L, "loc@test.ma", "LOCATAIRE");
        bien = new Bien();
        bien.setId(10L);
        bien.setReference("BIEN-10");
        bien.setProprietaire(user(3L, "prop@test.ma", "PROPRIETAIRE"));
        bien.setActif(true);

        when(utilisateurCourant.verifierGestionnaire()).thenReturn(gestionnaire);
    }

    @Test
    void creerContratInitialiseVersion1AuditEtOutbox() {
        ContratCreateRequest req = new ContratCreateRequest(
            "CTR-2026-01", 10L, 2L, null,
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            new BigDecimal("4000"), new BigDecimal("500"), 5, "Bail annuel"
        );

        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        when(utilisateurRepository.findById(2L)).thenReturn(Optional.of(locataire));
        when(contratRepository.save(any(Contrat.class))).thenAnswer(inv -> {
            Contrat c = inv.getArgument(0);
            c.setId(100L);
            return c;
        });
        when(versionRepository.save(any(VersionContrat.class))).thenAnswer(inv -> {
            VersionContrat v = inv.getArgument(0);
            v.setId(200L);
            return v;
        });

        ContratResponse res = contratService.creer(req);
        assertEquals(StatutContrat.BROUILLON, res.statut());
        assertEquals(1, res.versionCourante().numero());
        verify(auditRepository).save(any());
        verify(outboxService).publier(eq("CONTRAT_CREE"), eq(OutboxEvent.AGREGAT_CONTRAT), eq(100L), any());
    }

    @Test
    void signerRefuseChevauchementC1SurMemeBien() {
        Contrat c = contrat(100L, StatutContrat.VALIDE);
        VersionContrat v = version(200L, c, 1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

        Contrat autre = contrat(101L, StatutContrat.SIGNE);
        VersionContrat autreV = version(201L, autre, 1, LocalDate.of(2026, 6, 1), LocalDate.of(2027, 5, 31));

        when(contratRepository.findById(100L)).thenReturn(Optional.of(c));
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(contratRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(c));
        when(versionRepository.findByContrat_IdAndStatut(100L, StatutVersionContrat.VALIDEE)).thenReturn(Optional.of(v));
        when(versionRepository.findVersionsActivesPourBien(eq(10L), anyList(), eq(StatutVersionContrat.VALIDEE)))
            .thenReturn(List.of(autreV));

        assertThrows(BusinessException.class, () -> contratService.signer(100L));
    }

    @Test
    @SuppressWarnings("unchecked")
    void activerAvecOtpValideGenere12EcheancesEtRejetteMauvaisOtp() {
        Contrat c = contrat(100L, StatutContrat.SIGNE);
        VersionContrat v = version(200L, c, 1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

        when(contratRepository.findById(100L)).thenReturn(Optional.of(c));
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(contratRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(c));
        when(contratRepository.save(any(Contrat.class))).thenAnswer(inv -> inv.getArgument(0));
        when(contratRepository.saveAndFlush(any(Contrat.class))).thenAnswer(inv -> inv.getArgument(0));
        when(versionRepository.findByContrat_IdAndStatut(100L, StatutVersionContrat.VALIDEE)).thenReturn(Optional.of(v));
        when(versionRepository.findVersionsActivesPourBien(eq(10L), anyList(), eq(StatutVersionContrat.VALIDEE)))
            .thenReturn(List.of());

        // 1. Mauvais OTP -> OtpException (contrat reste SIGNE)
        doThrow(new OtpException("Code OTP invalide."))
            .when(otpService).verifyAndConsume(1L, 200L, 9L, "000000");
        assertThrows(OtpException.class, () -> contratService.activer(100L, new OtpVerificationRequest(9L, "000000")));
        assertEquals(StatutContrat.SIGNE, c.getStatut());

        // 2. Bon OTP -> ACTIF + 12 échéances générées
        doNothing().when(otpService).verifyAndConsume(1L, 200L, 9L, "654321");
        when(echeanceRepository.findPeriodesByContratId(100L)).thenReturn(Set.of());

        ContratResponse actif = contratService.activer(100L, new OtpVerificationRequest(9L, "654321"));
        assertEquals(StatutContrat.ACTIF, actif.statut());

        ArgumentCaptor<List<Echeance>> captor = ArgumentCaptor.forClass(List.class);
        verify(echeanceRepository).saveAll(captor.capture());
        assertEquals(12, captor.getValue().size());
        assertEquals(new BigDecimal("4500.00"), captor.getValue().get(0).getMontant());
    }

    @Test
    void avenantCreeVersion2EtPreserveLesEcheancesPasseesOuPayees() {
        Contrat c = contrat(100L, StatutContrat.ACTIF);
        VersionContrat v1 = version(200L, c, 1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31));

        Echeance jan = echeance(1L, c, "2026-01", new BigDecimal("4500.00"));
        Echeance fev = echeance(2L, c, "2026-02", new BigDecimal("4500.00"));
        Echeance mar = echeance(3L, c, "2026-03", new BigDecimal("4500.00"));

        when(contratRepository.findById(100L)).thenReturn(Optional.of(c));
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(contratRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(c));
        when(versionRepository.findVersionsActivesPourBien(eq(10L), anyList(), eq(StatutVersionContrat.VALIDEE)))
            .thenReturn(List.of(v1));
        when(versionRepository.findByContrat_IdAndStatut(100L, StatutVersionContrat.VALIDEE)).thenReturn(Optional.of(v1));
        when(versionRepository.findTopByContrat_IdOrderByNumeroDesc(100L)).thenReturn(Optional.of(v1));
        when(versionRepository.save(any(VersionContrat.class))).thenAnswer(inv -> {
            VersionContrat saved = inv.getArgument(0);
            saved.setId(201L);
            return saved;
        });
        when(versionRepository.saveAndFlush(any(VersionContrat.class))).thenAnswer(inv -> {
            VersionContrat saved = inv.getArgument(0);
            saved.setId(201L);
            return saved;
        });
        when(echeanceRepository.findByContrat_IdOrderByPeriodeAsc(100L)).thenReturn(List.of(jan, fev, mar));
        when(echeanceRepository.findPeriodesByContratId(100L)).thenReturn(Set.of("2026-01", "2026-02", "2026-03"));
        when(paiementRepository.existsByEcheance_IdAndStatutIn(eq(2L), anyList())).thenReturn(true); // Février déjà payé
        when(paiementRepository.existsByEcheance_IdAndStatutIn(eq(3L), anyList())).thenReturn(false);

        ContratAvenantRequest req = new ContratAvenantRequest(
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31),
            new BigDecimal("4800"), new BigDecimal("500"), 10, LocalDate.of(2026, 2, 1), "Révision annuelle"
        );

        ContratResponse updated = contratService.creerAvenant(100L, req);
        assertEquals(2, updated.versionCourante().numero());
        assertEquals(StatutVersionContrat.REMPLACEE, v1.getStatut());
        assertEquals(new BigDecimal("4500.00"), jan.getMontant()); // avant dateEffet -> inchangé
        assertEquals(new BigDecimal("4500.00"), fev.getMontant()); // déjà payé -> inchangé
        assertEquals(new BigDecimal("5300.00"), mar.getMontant()); // futur non payé -> ajusté
    }

    @Test
    void creerContratRefuseCandidatureNonAccepteeOuAutreBien() {
        Annonce annonceAutreBien = new Annonce();
        Bien autreBien = new Bien();
        autreBien.setId(99L);
        annonceAutreBien.setBien(autreBien);

        Candidature candidatureRefusee = new Candidature();
        candidatureRefusee.setId(7L);
        candidatureRefusee.setStatut(StatutCandidature.EN_ETUDE);
        candidatureRefusee.setAnnonce(annonceAutreBien);

        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        when(candidatureRepository.findById(7L)).thenReturn(Optional.of(candidatureRefusee));

        ContratCreateRequest req = new ContratCreateRequest(
            "CTR-CAND-1", 10L, 2L, 7L,
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            new BigDecimal("4000"), new BigDecimal("500"), 5, "Test"
        );
        assertThrows(BusinessException.class, () -> contratService.creer(req));

        candidatureRefusee.setStatut(StatutCandidature.ACCEPTEE);
        assertThrows(BusinessException.class, () -> contratService.creer(req));
    }

    @Test
    void signerDesactiveAnnoncePublieeIncompatible() {
        Contrat c = contrat(100L, StatutContrat.VALIDE);
        VersionContrat v = version(200L, c, 1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        Annonce annoncePubliee = new Annonce();
        annoncePubliee.setId(50L);
        annoncePubliee.setStatut(StatutAnnonce.PUBLIEE);

        when(contratRepository.findById(100L)).thenReturn(Optional.of(c));
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(contratRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(c));
        when(contratRepository.saveAndFlush(any(Contrat.class))).thenAnswer(inv -> inv.getArgument(0));
        when(versionRepository.findByContrat_IdAndStatut(100L, StatutVersionContrat.VALIDEE)).thenReturn(Optional.of(v));
        when(versionRepository.findVersionsActivesPourBien(eq(10L), anyList(), eq(StatutVersionContrat.VALIDEE)))
            .thenReturn(List.of());
        when(annonceRepository.trouverPublieesIncompatiblesPourBien(10L)).thenReturn(List.of(annoncePubliee));

        contratService.signer(100L);
        assertEquals(StatutAnnonce.DESACTIVEE, annoncePubliee.getStatut());
    }

    @Test
    void creerContratAvecCandidatureAccepteePromeutCandidatEnLocataire() {
        Utilisateur candidat = user(5L, "cand@test.ma", "CANDIDAT");
        Role roleLocataire = new Role();
        roleLocataire.setNom("LOCATAIRE");

        Annonce annonce = new Annonce();
        annonce.setBien(bien);

        Candidature candidature = new Candidature();
        candidature.setId(8L);
        candidature.setStatut(StatutCandidature.ACCEPTEE);
        candidature.setAnnonce(annonce);
        candidature.setCandidat(candidat);

        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        when(candidatureRepository.findById(8L)).thenReturn(Optional.of(candidature));
        when(utilisateurRepository.findById(5L)).thenReturn(Optional.of(candidat));
        when(roleRepository.findByNom("LOCATAIRE")).thenReturn(Optional.of(roleLocataire));
        when(utilisateurRepository.save(any(Utilisateur.class))).thenAnswer(inv -> inv.getArgument(0));
        when(contratRepository.save(any(Contrat.class))).thenAnswer(inv -> {
            Contrat c = inv.getArgument(0);
            c.setId(105L);
            return c;
        });
        when(versionRepository.save(any(VersionContrat.class))).thenAnswer(inv -> {
            VersionContrat v = inv.getArgument(0);
            v.setId(205L);
            return v;
        });

        ContratCreateRequest req = new ContratCreateRequest(
            "CTR-PROMO-1", 10L, 5L, 8L,
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            new BigDecimal("4000"), new BigDecimal("500"), 5, "Bail depuis candidature"
        );

        ContratResponse res = contratService.creer(req);
        assertEquals(8L, res.candidatureId());
        assertEquals("LOCATAIRE", candidat.getRole().getNom());
        verify(utilisateurRepository).save(candidat);
    }

    @Test
    void creerContratRefuseCandidatDifferentDeLaCandidatureOuSansCandidatureAcceptee() {
        Utilisateur candidat = user(5L, "cand@test.ma", "CANDIDAT");
        Utilisateur autreCandidat = user(6L, "autre@test.ma", "CANDIDAT");

        Annonce annonce = new Annonce();
        annonce.setBien(bien);

        Candidature candidature = new Candidature();
        candidature.setId(8L);
        candidature.setStatut(StatutCandidature.ACCEPTEE);
        candidature.setAnnonce(annonce);
        candidature.setCandidat(candidat);

        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        when(candidatureRepository.findById(8L)).thenReturn(Optional.of(candidature));
        when(utilisateurRepository.findById(6L)).thenReturn(Optional.of(autreCandidat));
        when(candidatureRepository.existsByCandidat_IdAndAnnonce_Bien_IdAndStatut(
            6L, 10L, StatutCandidature.ACCEPTEE)).thenReturn(false);

        ContratCreateRequest reqMismatch = new ContratCreateRequest(
            "CTR-BAD-1", 10L, 6L, 8L,
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            new BigDecimal("4000"), new BigDecimal("500"), 5, "Test"
        );
        assertThrows(BusinessException.class, () -> contratService.creer(reqMismatch));

        ContratCreateRequest reqSansDossier = new ContratCreateRequest(
            "CTR-BAD-2", 10L, 6L, null,
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            new BigDecimal("4000"), new BigDecimal("500"), 5, "Test"
        );
        assertThrows(IllegalArgumentException.class, () -> contratService.creer(reqSansDossier));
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

    private Contrat contrat(Long id, StatutContrat statut) {
        Contrat c = new Contrat();
        c.setId(id);
        c.setReference("CTR-" + id);
        c.setBien(bien);
        c.setLocataire(locataire);
        c.setGestionnaire(gestionnaire);
        c.setStatut(statut);
        return c;
    }

    private VersionContrat version(Long id, Contrat c, int num, LocalDate debut, LocalDate fin) {
        VersionContrat v = new VersionContrat();
        v.setId(id);
        v.setContrat(c);
        v.setNumero(num);
        v.setDateDebut(debut);
        v.setDateFin(fin);
        v.setLoyer(new BigDecimal("4000.00"));
        v.setCharges(new BigDecimal("500.00"));
        v.setJourEcheance(5);
        v.setStatut(StatutVersionContrat.VALIDEE);
        v.setDateEffet(debut);
        v.setAuteur(gestionnaire);
        return v;
    }

    private Echeance echeance(Long id, Contrat c, String periode, BigDecimal montant) {
        Echeance e = new Echeance();
        e.setId(id);
        e.setContrat(c);
        e.setPeriode(periode);
        e.setMontant(montant);
        e.setDateLimite(LocalDate.parse(periode + "-05"));
        return e;
    }
}
