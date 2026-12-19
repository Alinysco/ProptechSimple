package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.dto.request.BienCreateRequest;
import ma.ensaj.proptech.dto.response.BienResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.StatutAnnonce;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.repository.jpa.AnnonceRepository;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.CandidatureRepository;
import ma.ensaj.proptech.repository.jpa.ContratRepository;
import ma.ensaj.proptech.repository.jpa.IncidentRepository;
import ma.ensaj.proptech.repository.jpa.InterventionRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.repository.jpa.VisiteRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

/** Tests F1 — Création et archivage logique sécurisé d'un bien immobilier. */
class BienServiceTest {

    private BienRepository bienRepository;
    private UtilisateurRepository utilisateurRepository;
    private UtilisateurCourant utilisateurCourant;
    private AnnonceRepository annonceRepository;
    private VisiteRepository visiteRepository;
    private CandidatureRepository candidatureRepository;
    private ContratRepository contratRepository;
    private IncidentRepository incidentRepository;
    private InterventionRepository interventionRepository;
    private BienService bienService;

    @BeforeEach
    void setUp() {
        bienRepository = mock(BienRepository.class);
        utilisateurRepository = mock(UtilisateurRepository.class);
        utilisateurCourant = mock(UtilisateurCourant.class);
        annonceRepository = mock(AnnonceRepository.class);
        visiteRepository = mock(VisiteRepository.class);
        candidatureRepository = mock(CandidatureRepository.class);
        contratRepository = mock(ContratRepository.class);
        incidentRepository = mock(IncidentRepository.class);
        interventionRepository = mock(InterventionRepository.class);

        bienService = new BienService(
            bienRepository, utilisateurRepository, utilisateurCourant,
            annonceRepository, visiteRepository, candidatureRepository,
            contratRepository, incidentRepository, interventionRepository
        );
    }

    @Test
    void creerBienValideEtRefuseReferenceDupliquee() {
        Role propRole = new Role();
        propRole.setNom("PROPRIETAIRE");
        Utilisateur prop = new Utilisateur();
        prop.setId(2L);
        prop.setActif(true);
        prop.setRole(propRole);

        BienCreateRequest req = new BienCreateRequest(
            "BIEN-001", "12 rue Atlas", "El Jadida", "APPARTEMENT", new BigDecimal("80.00"), 2L
        );

        when(bienRepository.existsByReference("BIEN-001")).thenReturn(false);
        when(utilisateurRepository.findById(2L)).thenReturn(Optional.of(prop));
        when(bienRepository.save(any(Bien.class))).thenAnswer(inv -> {
            Bien b = inv.getArgument(0);
            b.setId(10L);
            return b;
        });

        BienResponse created = bienService.create(req);
        assertEquals(10L, created.id());
        assertEquals("BIEN-001", created.reference());
        assertTrue(created.actif());

        when(bienRepository.existsByReference("BIEN-001")).thenReturn(true);
        assertThrows(BusinessException.class, () -> bienService.create(req));
    }

    @Test
    void archiverReussitQuandAucuneDependanceActiveNExiste() {
        Bien bien = new Bien();
        bien.setId(10L);
        bien.setActif(true);

        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));

        bienService.archiver(10L);

        assertFalse(bien.isActif());
    }

    @Test
    void archiverBloqueSiContratActifOuAnnoncePublieeOuIncidentOuvert() {
        Bien bien = new Bien();
        bien.setId(10L);
        bien.setActif(true);

        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(annonceRepository.existsByBien_IdAndStatut(10L, StatutAnnonce.PUBLIEE)).thenReturn(true);
        when(contratRepository.existsByBien_IdAndStatutIn(eq(10L), anyCollection())).thenReturn(true);
        when(incidentRepository.existsByBien_IdAndStatutNot(10L, Incident.CLOTURE)).thenReturn(true);

        BusinessException ex = assertThrows(BusinessException.class, () -> bienService.archiver(10L));
        assertTrue(bien.isActif());
        assertTrue(ex.getMessage().contains("annonce"));
        assertTrue(ex.getMessage().contains("contrat"));
        assertTrue(ex.getMessage().contains("incident"));
    }
}
