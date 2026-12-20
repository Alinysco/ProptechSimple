package ma.ensaj.proptech.controller;
//test
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import ma.ensaj.proptech.controller.api.AuthController;
import ma.ensaj.proptech.controller.api.ContratApiController;
import ma.ensaj.proptech.controller.api.PaymentCallbackController;
import ma.ensaj.proptech.dto.request.LoginRequest;
import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.dto.response.ContratResponse;
import ma.ensaj.proptech.dto.response.PaymentCallbackResponse;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.GlobalApiExceptionHandler;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.integration.PaymentCallbackSignatureService;
import ma.ensaj.proptech.service.AuthService;
import ma.ensaj.proptech.service.ContratService;
import ma.ensaj.proptech.service.PaiementService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Tests API REST + GlobalApiExceptionHandler (401 HMAC, 200 OK, 404, 409). */
class ApiControllersTest {

    private MockMvc mockMvc;
    private AuthService authService;
    private PaiementService paiementService;
    private ContratService contratService;
    private PaymentCallbackSignatureService signatureService;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        paiementService = mock(PaiementService.class);
        contratService = mock(ContratService.class);
        signatureService = new PaymentCallbackSignatureService("secret-api-test-proptech");
        objectMapper = JsonMapper.builder().build();

        mockMvc = MockMvcBuilders.standaloneSetup(
                new AuthController(authService),
                new PaymentCallbackController(signatureService, paiementService),
                new ContratApiController(contratService, paiementService)
            )
            .setControllerAdvice(new GlobalApiExceptionHandler())
            .build();
    }

    @Test
    void callbackSansSignatureRetourne401EtAvecSignatureValideRetourne200() throws Exception {
        PaymentCallbackRequest req = new PaymentCallbackRequest(
            "REF-100", 12L, new BigDecimal("3800.00"), StatutPaiement.CONFIRME, "Paiement OK"
        );
        String body = objectMapper.writeValueAsString(req);

        // Sans signature -> 401 Unauthorized
        mockMvc.perform(post("/api/integrations/paiements/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401));

        // Avec signature HMAC valide -> 200 OK
        String sig = signatureService.signer(req);
        when(paiementService.traiterCallback(any()))
            .thenReturn(new PaymentCallbackResponse("REF-100", StatutPaiement.CONFIRME, false, "Paiement confirmé."));

        mockMvc.perform(post("/api/integrations/paiements/callback")
                .header(PaymentCallbackSignatureService.SIGNATURE_HEADER, sig)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statut").value("CONFIRME"))
            .andExpect(jsonPath("$.dejaTraite").value(false));
    }

    @Test
    void contratApiRetourne200Ou404Ou409SelonLeCas() throws Exception {
        ContratResponse contrat = new ContratResponse(
            1L, "CTR-001", StatutContrat.ACTIF, 10L, "BIEN-10",
            2L, "loc@test.ma", 1L, "gest@test.ma", null, LocalDateTime.now(), null
        );
        when(contratService.trouverParId(1L)).thenReturn(contrat);
        when(contratService.trouverParId(999L)).thenThrow(new ResourceNotFoundException("Contrat introuvable."));
        when(contratService.signer(1L)).thenThrow(BusinessException.conflict("Chevauchement détecté."));

        mockMvc.perform(get("/api/contrats/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.reference").value("CTR-001"));

        mockMvc.perform(get("/api/contrats/999"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(post("/api/contrats/1/signer"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void loginAvecMauvaisMotDePasseRetourne401() throws Exception {
        when(authService.login(any(LoginRequest.class)))
            .thenThrow(new BadCredentialsException("Bad credentials"));

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"gestionnaire@test.ma\",\"password\":\"mauvais\"}"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401));
    }
}
