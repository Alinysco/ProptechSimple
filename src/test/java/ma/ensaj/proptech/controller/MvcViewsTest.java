package ma.ensaj.proptech.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ma.ensaj.proptech.config.SecurityConfig;
import ma.ensaj.proptech.controller.mvc.AuthMvcController;
import ma.ensaj.proptech.controller.mvc.ContratMvcController;
import ma.ensaj.proptech.controller.mvc.EcheanceMvcController;
import ma.ensaj.proptech.controller.mvc.IncidentController;
import ma.ensaj.proptech.controller.mvc.MvcModelAdvice;
import ma.ensaj.proptech.controller.mvc.ReportingController;
import ma.ensaj.proptech.dto.response.IncidentResponse;
import ma.ensaj.proptech.dto.response.IndicateursResponse;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.GlobalMvcExceptionHandler;
import ma.ensaj.proptech.security.CustomOidcUserService;
import ma.ensaj.proptech.security.CustomUserDetailsService;
import ma.ensaj.proptech.security.UtilisateurCourant;
import ma.ensaj.proptech.service.ContratService;
import ma.ensaj.proptech.service.IncidentService;
import ma.ensaj.proptech.service.InterventionService;
import ma.ensaj.proptech.service.PaiementService;
import ma.ensaj.proptech.service.ReportingService;
import ma.ensaj.proptech.service.UtilisateurService;

/** Tests MVC Thymeleaf — vérifie le rendu HTML réel et la sécurité par rôle. */
@WebMvcTest(controllers = {
    AuthMvcController.class,
    ContratMvcController.class,
    EcheanceMvcController.class,
    ReportingController.class,
    IncidentController.class
})
@Import({
    SecurityConfig.class,
    MvcModelAdvice.class,
    GlobalMvcExceptionHandler.class,
    ma.ensaj.proptech.config.PasswordConfig.class
})
class MvcViewsTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UtilisateurService utilisateurService;

    @MockitoBean
    private ContratService contratService;

    @MockitoBean
    private PaiementService paiementService;

    @MockitoBean
    private ReportingService reportingService;

    @MockitoBean
    private IncidentService incidentService;

    @MockitoBean
    private InterventionService interventionService;

    @MockitoBean
    private UtilisateurCourant utilisateurCourant;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private CustomOidcUserService customOidcUserService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void pagesPubliquesLoginEtRegisterSontAccessibles() throws Exception {
        mockMvc.perform(get("/login"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("PropTech")));

        mockMvc.perform(get("/register"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("_csrf")));
    }

    @Test
    void gestionnaireAfficheContratsEcheancesEtReportingAvecNavigationUnifiee() throws Exception {
        Role role = new Role();
        role.setNom("GESTIONNAIRE");
        Utilisateur gest = new Utilisateur();
        gest.setId(1L);
        gest.setEmail("gest@test.ma");
        gest.setActif(true);
        gest.setRole(role);

        when(utilisateurCourant.get()).thenReturn(gest);
        when(contratService.lister(any(), any(), any())).thenReturn(new PageImpl<>(List.of()));
        when(paiementService.listerEcheances(any(), any())).thenReturn(new PageImpl<>(List.of()));
        when(reportingService.indicateurs(any(), any(), any())).thenReturn(new IndicateursResponse(
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), LocalDate.of(2026, 6, 1),
            BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0L, BigDecimal.ZERO,
            0, 0, 0, 0, 0, 0L, 0L, BigDecimal.ZERO, List.of(), List.of()
        ));

        mockMvc.perform(get("/contrats").with(user("gest@test.ma").roles("GESTIONNAIRE")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Contrats")))
            .andExpect(content().string(containsString("Patrimoine immobilier")));

        mockMvc.perform(get("/echeances").with(user("gest@test.ma").roles("GESTIONNAIRE")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Échéances")));

        mockMvc.perform(get("/reporting").with(user("gest@test.ma").roles("GESTIONNAIRE")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Reporting")));
    }

    @Test
    void detailIncidentAfficheBienTypePourProprietaireEtRefuseRoleNonAutorise() throws Exception {
        IncidentResponse inc = new IncidentResponse(
            12L, "Fuite lavabo", "PLOMBERIE", "URGENTE", "OUVERT",
            java.time.LocalDateTime.now(), 10L, "BIEN-10", "loc@test.ma", "APPARTEMENT"
        );
        when(incidentService.detail(12L, "prop@test.ma")).thenReturn(inc);
        when(interventionService.parIncident(12L, "prop@test.ma")).thenReturn(List.of());

        Role propRole = new Role();
        propRole.setNom("PROPRIETAIRE");
        Utilisateur prop = new Utilisateur();
        prop.setId(2L);
        prop.setEmail("prop@test.ma");
        prop.setActif(true);
        prop.setRole(propRole);
        when(utilisateurCourant.get()).thenReturn(prop);

        mockMvc.perform(get("/incidents/12").with(user("prop@test.ma").roles("PROPRIETAIRE")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("APPARTEMENT")))
            .andExpect(content().string(containsString("Interventions associées")));

        mockMvc.perform(get("/incidents/12").with(user("candidat@test.ma").roles("CANDIDAT")))
            .andExpect(status().isForbidden());
    }

    @Test
    void formulaireNouveauContratAfficheCandidaturesAccepteesEtCandidatAccepte() throws Exception {
        Role role = new Role();
        role.setNom("GESTIONNAIRE");
        Utilisateur gest = new Utilisateur();
        gest.setId(1L);
        gest.setEmail("gest@test.ma");
        gest.setActif(true);
        gest.setRole(role);

        when(utilisateurCourant.get()).thenReturn(gest);
        when(contratService.listerCandidaturesAcceptees()).thenReturn(List.of(
            new ContratService.CandidatureOption(
                8L, 10L, "BIEN-10", 5L, "cand@test.ma", "Studio centre",
                new BigDecimal("3500.00"), new BigDecimal("300.00"), LocalDate.of(2026, 5, 1)
            )
        ));
        when(contratService.listerBiensActifs()).thenReturn(List.of(
            new ContratService.BienOption(10L, "BIEN-10", "El Jadida", "12 rue Mohammed V")
        ));
        when(contratService.listerLocatairesActifs()).thenReturn(List.of(
            new ContratService.LocataireOption(5L, "cand@test.ma", "CANDIDAT")
        ));

        mockMvc.perform(get("/contrats/nouveau").with(user("gest@test.ma").roles("GESTIONNAIRE")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("id=\"candidatureId\"")))
            .andExpect(content().string(containsString("Dossier #8")))
            .andExpect(content().string(containsString("cand@test.ma (Candidat accepté)")));
    }
}
