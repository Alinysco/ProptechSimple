package ma.ensaj.proptech.controller.api;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import ma.ensaj.proptech.config.OpenApiConfig;
import ma.ensaj.proptech.dto.response.ApiErrorResponse;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.dto.response.PaymentCallbackResponse;
import ma.ensaj.proptech.integration.PaymentCallbackSignatureService;
import ma.ensaj.proptech.service.PaiementService;

@RestController
@RequestMapping("/api/integrations/paiements")
@RequiredArgsConstructor
@Tag(name = "Intégration paiement", description = "Notifications du prestataire : signature obligatoire et traitement idempotent.")
public class PaymentCallbackController {

    private final PaymentCallbackSignatureService signatureService;
    private final PaiementService paiementService;

    @PostMapping("/callback")
    @Operation(summary = "Recevoir une notification de paiement",
        description = "Ne nécessite pas de JWT utilisateur. Une signature valide dans X-Payment-Signature est obligatoire. "
            + "Une notification déjà traitée retourne dejaTraite=true sans créer un second paiement. "
            + "Seuls les statuts CONFIRME et REFUSE sont acceptés.",
        security = @SecurityRequirement(name = OpenApiConfig.PAYMENT_SIGNATURE))
    @ApiResponse(responseCode = "200", description = "Notification traitée ou déjà traitée.")
    @ApiResponse(responseCode = "400", description = "Notification invalide.", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "401", description = "Signature absente ou invalide.", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Échéance introuvable.", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Montant, référence, solde ou transition incohérents.", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public ResponseEntity<PaymentCallbackResponse> recevoirCallback(
            @Parameter(hidden = true) @RequestHeader(value = PaymentCallbackSignatureService.SIGNATURE_HEADER, required = false) String signature,
            @Valid @RequestBody PaymentCallbackRequest request) {

        signatureService.verifierSignature(request, signature);
        return ResponseEntity.ok(paiementService.traiterCallback(request));
    }
}
