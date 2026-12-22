package ma.ensaj.proptech.controller;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.configuration.SpringDocSecurityConfiguration;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springdoc.core.properties.SwaggerUiOAuthProperties;
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration;
import org.springdoc.webmvc.ui.SwaggerConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import ma.ensaj.proptech.config.OpenApiConfig;
import ma.ensaj.proptech.config.PasswordConfig;
import ma.ensaj.proptech.config.SecurityConfig;
import ma.ensaj.proptech.controller.api.*;
import ma.ensaj.proptech.security.CustomOidcUserService;
import ma.ensaj.proptech.security.CustomUserDetailsService;
import ma.ensaj.proptech.security.UtilisateurCourant;
import ma.ensaj.proptech.integration.PaymentCallbackSignatureService;
import ma.ensaj.proptech.service.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Génération réelle de la spécification et sécurité HTTP, sans Oracle/MongoDB. */
@WebMvcTest(controllers = {
    AuthController.class, BienApiController.class, AffectationAgentBienApiController.class,
    DisponibiliteApiController.class, EquipementApiController.class, DocumentApiController.class,
    AnnonceApiController.class, CreneauAgentApiController.class, VisiteApiController.class,
    CandidatureApiController.class, ContratApiController.class, EcheanceApiController.class,
    PaymentCallbackController.class
})
@Import({OpenApiConfig.class, SecurityConfig.class, PasswordConfig.class})
@ImportAutoConfiguration({SpringDocConfiguration.class, SpringDocWebMvcConfiguration.class,
    SpringDocSecurityConfiguration.class, SwaggerConfig.class})
@EnableConfigurationProperties({SpringDocConfigProperties.class, SwaggerUiConfigProperties.class,
    SwaggerUiOAuthProperties.class})
@MockitoBean(types = {
    AuthService.class, BienService.class, AffectationAgentBienService.class, DisponibiliteService.class,
    EquipementService.class, DocumentService.class, AnnonceService.class, CreneauAgentService.class,
    VisiteService.class, CandidatureService.class, PieceCandidatureService.class, ContratService.class,
    PaiementService.class, PaymentCallbackSignatureService.class, UtilisateurCourant.class,
    CustomUserDetailsService.class, CustomOidcUserService.class, JwtDecoder.class
})
class OpenApiDocumentationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RequestMappingHandlerMapping handlerMapping;

    @Test
    void specificationPubliqueDocumenteToutesLesOperationsRestEtAucunePageMvc() throws Exception {
        JsonNode api = specification();
        assertEquals("PropTech — API de gestion immobilière", api.at("/info/title").asText());
        JsonNode paths = api.path("paths");
        assertFalse(paths.isEmpty());
        paths.properties().forEach(entry -> assertTrue(entry.getKey().startsWith("/api/")));

        handlerMapping.getHandlerMethods().forEach((mapping, handler) -> {
            if (handler.getBeanType().getPackageName().equals("ma.ensaj.proptech.controller.api")) {
                mapping.getPatternValues().forEach(path -> mapping.getMethodsCondition().getMethods().forEach(method -> {
                    JsonNode operation = paths.path(path).path(method.name().toLowerCase(Locale.ROOT));
                    assertFalse(operation.isMissingNode(), method + " " + path);
                    assertFalse(operation.path("summary").asText().isBlank(), "Résumé manquant : " + path);
                }));
            }
        });
        assertFalse(paths.has("/login"));
        assertFalse(paths.has("/reporting"));
    }

    @Test
    void securiteDistingueJwtConnexionPubliqueEtSignaturePrestataire() throws Exception {
        JsonNode api = specification();
        assertEquals("http", api.at("/components/securitySchemes/bearerAuth/type").asText());
        assertEquals("bearer", api.at("/components/securitySchemes/bearerAuth/scheme").asText());
        assertTrue(api.path("security").get(0).has("bearerAuth"));
        JsonNode loginSecurity = api.path("paths").path("/api/auth/login").path("post").path("security");
        assertTrue(loginSecurity.isArray() && loginSecurity.isEmpty(), "Le login ne doit pas hériter du JWT.");

        JsonNode callback = api.path("paths").path("/api/integrations/paiements/callback").path("post");
        assertEquals(1, callback.path("security").size());
        assertTrue(callback.path("security").get(0).has("paymentSignature"));
        assertFalse(callback.path("security").get(0).has("bearerAuth"));
        assertEquals("X-Payment-Signature", api.at("/components/securitySchemes/paymentSignature/name").asText());
        assertFalse(callback.path("parameters").toString().contains("X-Payment-Signature"), "La signature est saisie via Authorize, pas un paramètre dupliqué.");

        mockMvc.perform(get("/api/biens")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/contrats")).andExpect(status().is3xxRedirection());
    }

    @Test
    void swaggerUiEtExportYamlSontAccessiblesSansConnexion() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/swagger-ui/index.html"));
        mockMvc.perform(get("/swagger-ui/index.html"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Swagger UI")));
        mockMvc.perform(get("/v3/api-docs/swagger-config"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.url").value("/v3/api-docs"))
            .andExpect(jsonPath("$.persistAuthorization").value(false));
        mockMvc.perform(get("/swagger-ui/swagger-ui-bundle.js")).andExpect(status().isOk());
        mockMvc.perform(get("/swagger-ui/swagger-initializer.js"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("/v3/api-docs/swagger-config")));
        mockMvc.perform(get("/v3/api-docs.yaml"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("openapi:")));
    }

    @Test
    void schemasDocumententCreationSuppressionFichiersFiltresEtErreurs() throws Exception {
        JsonNode api = specification();
        JsonNode paths = api.path("paths");
        assertTrue(paths.path("/api/biens").path("post").path("responses").has("201"));
        assertFalse(paths.path("/api/biens").path("post").path("responses").has("200"));
        assertTrue(paths.path("/api/biens/{id}").path("delete").path("responses").has("204"));
        assertFalse(paths.path("/api/biens/{id}").path("delete").path("responses").has("200"));
        assertEquals("#/components/schemas/ApiErrorResponse", paths.path("/api/biens/{id}").path("get")
            .path("responses").path("404").path("content").path("application/json").path("schema").path("$ref").asText());
        assertTrue(api.at("/components/schemas/ApiErrorResponse/properties").has("fieldErrors"));
        assertTrue(api.at("/components/schemas/LoginRequest/properties/password/writeOnly").asBoolean());

        JsonNode upload = paths.path("/api/biens/{bienId}/documents").path("post");
        JsonNode uploadSchema = resolveSchema(api, upload.path("requestBody").path("content").path("multipart/form-data").path("schema"));
        assertEquals("binary", uploadSchema.path("properties").path("file").path("format").asText());
        JsonNode pieceUpload = paths.path("/api/candidatures/{id}/pieces").path("post");
        JsonNode pieceSchema = resolveSchema(api, pieceUpload.path("requestBody").path("content").path("multipart/form-data").path("schema"));
        assertEquals("binary", pieceSchema.path("properties").path("fichier").path("format").asText());
        assertEquals("binary", paths.path("/api/biens/{bienId}/documents/{id}/download").path("get")
            .path("responses").path("200").path("content").path("application/pdf").path("schema").path("format").asText());

        List<String> filters = paths.path("/api/annonces/catalogue").path("get").path("parameters")
            .valueStream().map(p -> p.path("name").asText()).toList();
        assertTrue(filters.containsAll(List.of("ville", "type", "budget", "surface", "date", "page", "taille")));
    }

    private JsonNode specification() throws Exception {
        String json = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(json);
    }

    private JsonNode resolveSchema(JsonNode api, JsonNode schema) {
        return schema.has("$ref") ? api.at(schema.path("$ref").asText().substring(1)) : schema;
    }
}
