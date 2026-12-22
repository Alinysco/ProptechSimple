package ma.ensaj.proptech.controller.api;

import java.net.URI;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.ContratAvenantRequest;
import ma.ensaj.proptech.dto.request.ContratCreateRequest;
import ma.ensaj.proptech.dto.request.OtpVerificationRequest;
import ma.ensaj.proptech.dto.response.ContratResponse;
import ma.ensaj.proptech.dto.response.EcheanceResponse;
import ma.ensaj.proptech.dto.response.JournalAuditResponse;
import ma.ensaj.proptech.dto.response.OtpResponse;
import ma.ensaj.proptech.dto.response.VersionContratResponse;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.service.ContratService;
import ma.ensaj.proptech.service.PaiementService;

@RestController
@RequestMapping("/api/contrats")
@RequiredArgsConstructor
@Tag(name = "Contrats", description = "Lecture par le gestionnaire ou les parties autorisées. Modifications réservées au gestionnaire ; versions et audit conservés.")
public class ContratApiController {

    private final ContratService contratService;
    private final PaiementService paiementService;

    @GetMapping
    @Operation(summary = "Lister les contrats autorisés", description = "Filtres facultatifs par statut et bien ; pagination à partir de page=0.")
    public ResponseEntity<Page<ContratResponse>> lister(
            @RequestParam(required = false) StatutContrat statut,
            @RequestParam(required = false) @Min(1) Long bienId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {

        PageRequest pageable = PageRequest.of(page, taille, Sort.by("id").descending());
        return ResponseEntity.ok(contratService.lister(statut, bienId, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un contrat")
    public ResponseEntity<ContratResponse> trouverParId(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(contratService.trouverParId(id));
    }

    @GetMapping("/{id}/versions")
    @Operation(summary = "Consulter les versions d'un contrat")
    public ResponseEntity<List<VersionContratResponse>> listerVersions(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(contratService.listerVersions(id));
    }

    @GetMapping("/{id}/audit")
    @Operation(summary = "Consulter le journal d'audit d'un contrat")
    public ResponseEntity<List<JournalAuditResponse>> listerAudit(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(contratService.listerAudit(id));
    }

    @GetMapping("/{id}/echeances")
    @Operation(summary = "Consulter les échéances d'un contrat")
    public ResponseEntity<List<EcheanceResponse>> listerEcheances(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(paiementService.listerParContrat(id));
    }

    @PostMapping
    @Operation(summary = "Préparer un contrat en brouillon")
    @ApiResponse(responseCode = "201", description = "Contrat créé ; URI dans l'en-tête Location.")
    public ResponseEntity<ContratResponse> creer(@Valid @RequestBody ContratCreateRequest request) {
        ContratResponse response = contratService.creer(request);
        URI location = URI.create("/api/contrats/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @PostMapping("/{id}/valider")
    @Operation(summary = "Valider un contrat en brouillon")
    public ResponseEntity<ContratResponse> valider(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(contratService.valider(id));
    }

    @PostMapping("/{id}/signer")
    @Operation(summary = "Marquer un contrat validé comme signé", description = "Réserve la période après contrôle des chevauchements sous verrou Oracle. Aucun service externe de signature électronique n'est appelé.")
    public ResponseEntity<ContratResponse> signer(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(contratService.signer(id));
    }

    @PostMapping("/{id}/otp")
    @Operation(summary = "Demander un OTP d'activation", description = "Contrat signé requis. Le code est envoyé par e-mail et lié au gestionnaire et à la version du contrat. Renvois limités.")
    public ResponseEntity<OtpResponse> demanderOtpActivation(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(contratService.demanderOtpActivation(id));
    }

    @PostMapping("/{id}/activer")
    @Operation(summary = "Activer un contrat avec un OTP", description = "Vérifie et consomme le challenge OTP, contrôle les chevauchements et génère les échéances dans la transaction d'activation.")
    public ResponseEntity<ContratResponse> activer(
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody OtpVerificationRequest otpRequest) {

        return ResponseEntity.ok(contratService.activer(id, otpRequest));
    }

    @PostMapping("/{id}/avenants")
    @Operation(summary = "Créer un avenant versionné", description = "Motif obligatoire ; les versions précédentes sont conservées.")
    public ResponseEntity<ContratResponse> creerAvenant(
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody ContratAvenantRequest request) {

        return ResponseEntity.ok(contratService.creerAvenant(id, request));
    }

    @PostMapping("/{id}/annuler")
    @Operation(summary = "Annuler un contrat avant activation")
    public ResponseEntity<ContratResponse> annuler(
            @PathVariable @Min(1) Long id,
            @RequestParam(required = false) String motif) {

        return ResponseEntity.ok(contratService.annuler(id, motif));
    }

    @PostMapping("/{id}/terminer")
    @Operation(summary = "Marquer un contrat actif comme terminé")
    public ResponseEntity<ContratResponse> terminer(
            @PathVariable @Min(1) Long id,
            @RequestParam(required = false) String motif) {

        return ResponseEntity.ok(contratService.terminer(id, motif));
    }

    @PostMapping("/{id}/resilier")
    @Operation(summary = "Résilier un contrat actif")
    public ResponseEntity<ContratResponse> resilier(
            @PathVariable @Min(1) Long id,
            @RequestParam(required = false) String motif) {

        return ResponseEntity.ok(contratService.resilier(id, motif));
    }
}
