package ma.ensaj.proptech.controller.api;

import java.net.URI;
import java.util.List;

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
public class ContratApiController {

    private final ContratService contratService;
    private final PaiementService paiementService;

    @GetMapping
    public ResponseEntity<Page<ContratResponse>> lister(
            @RequestParam(required = false) StatutContrat statut,
            @RequestParam(required = false) @Min(1) Long bienId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {

        PageRequest pageable = PageRequest.of(page, taille, Sort.by("id").descending());
        return ResponseEntity.ok(contratService.lister(statut, bienId, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ContratResponse> trouverParId(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(contratService.trouverParId(id));
    }

    @GetMapping("/{id}/versions")
    public ResponseEntity<List<VersionContratResponse>> listerVersions(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(contratService.listerVersions(id));
    }

    @GetMapping("/{id}/audit")
    public ResponseEntity<List<JournalAuditResponse>> listerAudit(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(contratService.listerAudit(id));
    }

    @GetMapping("/{id}/echeances")
    public ResponseEntity<List<EcheanceResponse>> listerEcheances(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(paiementService.listerParContrat(id));
    }

    @PostMapping
    public ResponseEntity<ContratResponse> creer(@Valid @RequestBody ContratCreateRequest request) {
        ContratResponse response = contratService.creer(request);
        URI location = URI.create("/api/contrats/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @PostMapping("/{id}/valider")
    public ResponseEntity<ContratResponse> valider(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(contratService.valider(id));
    }

    @PostMapping("/{id}/signer")
    public ResponseEntity<ContratResponse> signer(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(contratService.signer(id));
    }

    @PostMapping("/{id}/otp")
    public ResponseEntity<OtpResponse> demanderOtpActivation(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(contratService.demanderOtpActivation(id));
    }

    @PostMapping("/{id}/activer")
    public ResponseEntity<ContratResponse> activer(
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody OtpVerificationRequest otpRequest) {

        return ResponseEntity.ok(contratService.activer(id, otpRequest));
    }

    @PostMapping("/{id}/avenants")
    public ResponseEntity<ContratResponse> creerAvenant(
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody ContratAvenantRequest request) {

        return ResponseEntity.ok(contratService.creerAvenant(id, request));
    }

    @PostMapping("/{id}/annuler")
    public ResponseEntity<ContratResponse> annuler(
            @PathVariable @Min(1) Long id,
            @RequestParam(required = false) String motif) {

        return ResponseEntity.ok(contratService.annuler(id, motif));
    }

    @PostMapping("/{id}/terminer")
    public ResponseEntity<ContratResponse> terminer(
            @PathVariable @Min(1) Long id,
            @RequestParam(required = false) String motif) {

        return ResponseEntity.ok(contratService.terminer(id, motif));
    }

    @PostMapping("/{id}/resilier")
    public ResponseEntity<ContratResponse> resilier(
            @PathVariable @Min(1) Long id,
            @RequestParam(required = false) String motif) {

        return ResponseEntity.ok(contratService.resilier(id, motif));
    }
}
