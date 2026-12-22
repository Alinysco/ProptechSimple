package ma.ensaj.proptech.config;

import java.util.Arrays;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import ma.ensaj.proptech.controller.api.AuthController;
import ma.ensaj.proptech.controller.api.PaymentCallbackController;
import ma.ensaj.proptech.dto.response.ApiErrorResponse;
import ma.ensaj.proptech.integration.PaymentCallbackSignatureService;

/** Documentation des API REST ; ne modifie pas les autorisations Spring Security. */
@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH = "bearerAuth";
    public static final String PAYMENT_SIGNATURE = "paymentSignature";

    @Bean
    public OpenAPI proptechOpenApi() {
        OpenAPI api = new OpenAPI()
            .info(new Info()
                .title("PropTech — API de gestion immobilière")
                .version("v1")
                .description("API REST du patrimoine, des annonces, visites, candidatures, contrats et paiements. "
                    + "Se connecter via POST /api/auth/login, puis coller accessToken dans Authorize (bearerAuth). "
                    + "Les droits par rôle et par ressource restent contrôlés côté serveur. "
                    + "La connexion Google OIDC concerne les pages MVC, hors de cette documentation. "
                    + "Le callback de paiement utilise sa propre signature, pas un JWT utilisateur."))
            .components(new Components()
                .addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                    .type(SecurityScheme.Type.HTTP)
                    .scheme("bearer")
                    .bearerFormat("JWT")
                    .description("Jeton accessToken obtenu via POST /api/auth/login. Saisir le jeton seul, sans préfixe Bearer."))
                .addSecuritySchemes(PAYMENT_SIGNATURE, new SecurityScheme()
                    .type(SecurityScheme.Type.APIKEY)
                    .in(SecurityScheme.In.HEADER)
                    .name(PaymentCallbackSignatureService.SIGNATURE_HEADER)
                    .description("Signature HMAC-SHA256 fournie par le prestataire ou le simulateur. "
                        + "Saisir uniquement la signature de cette notification, jamais le secret serveur. "
                        + "Swagger UI ne calcule pas cette signature.")))
            .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
        ModelConverters.getInstance().read(ApiErrorResponse.class).forEach(api.getComponents()::addSchemas);
        return api;
    }

    /** Erreurs communes ; les réponses propres à une opération restent prioritaires. */
    @Bean
    public OperationCustomizer apiErrorResponses() {
        return (operation, handler) -> {
            if (!handler.getBeanType().getPackageName().equals("ma.ensaj.proptech.controller.api")
                    || AuthController.class.isAssignableFrom(handler.getBeanType())
                    || PaymentCallbackController.class.isAssignableFrom(handler.getBeanType())) {
                return operation;
            }

            operation.getResponses().putIfAbsent("400", errorResponse("Paramètres ou corps de requête invalides."));
            // Le filtre Resource Server peut répondre sans corps JSON, avant le ControllerAdvice.
            operation.getResponses().putIfAbsent("401", new ApiResponse().description("JWT absent, invalide ou expiré."));
            operation.getResponses().putIfAbsent("403", new ApiResponse().description("Rôle ou accès à la ressource refusé ; le service métier peut retourner ApiErrorResponse."));

            if (Arrays.stream(handler.getMethodParameters()).anyMatch(p -> p.hasParameterAnnotation(PathVariable.class))) {
                operation.getResponses().putIfAbsent("404", errorResponse("Ressource introuvable ou non visible pour cet utilisateur."));
            }
            RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), RequestMapping.class);
            if (mapping != null && Arrays.stream(mapping.method()).anyMatch(m -> m != RequestMethod.GET && m != RequestMethod.HEAD)) {
                operation.getResponses().putIfAbsent("409", errorResponse("Conflit métier : état, période, référence ou solde incompatible avec l'opération."));
            }
            if (mapping != null && Arrays.asList(mapping.consumes()).contains("multipart/form-data")) {
                operation.getResponses().putIfAbsent("413", errorResponse("Fichier ou requête dépassant la limite d'envoi."));
            }
            return operation;
        };
    }

    private ApiResponse errorResponse(String description) {
        return new ApiResponse().description(description).content(new Content().addMediaType(
            "application/json", new MediaType().schema(new Schema<>().$ref("#/components/schemas/ApiErrorResponse"))
        ));
    }
}
