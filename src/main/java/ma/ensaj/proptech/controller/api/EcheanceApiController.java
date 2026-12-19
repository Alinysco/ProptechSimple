package ma.ensaj.proptech.controller.api;

import java.net.URI;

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
import ma.ensaj.proptech.dto.request.PaiementCreateRequest;
import ma.ensaj.proptech.dto.response.EcheanceResponse;
import ma.ensaj.proptech.dto.response.PaiementResponse;
import ma.ensaj.proptech.service.PaiementService;

@RestController
@RequestMapping("/api/echeances")
@RequiredArgsConstructor
public class EcheanceApiController {

    private final PaiementService paiementService;

    @GetMapping
    public ResponseEntity<Page<EcheanceResponse>> lister(
            @RequestParam(required = false) @Min(1) Long contratId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {

        PageRequest pageable = PageRequest.of(page, taille, Sort.by("dateLimite").ascending());
        return ResponseEntity.ok(paiementService.listerEcheances(contratId, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<EcheanceResponse> trouverParId(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(paiementService.trouverEcheanceParId(id));
    }

    @PostMapping("/{id}/paiements")
    public ResponseEntity<PaiementResponse> declarerPaiement(
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody PaiementCreateRequest request) {

        PaiementResponse response = paiementService.declarerPaiement(id, request);
        URI location = URI.create("/api/echeances/" + id);
        return ResponseEntity.created(location).body(response);
    }

    @PostMapping("/paiements/{paiementId}/confirmer")
    public ResponseEntity<PaiementResponse> confirmerPaiement(@PathVariable @Min(1) Long paiementId) {
        return ResponseEntity.ok(paiementService.confirmerPaiement(paiementId));
    }

    @PostMapping("/paiements/{paiementId}/refuser")
    public ResponseEntity<PaiementResponse> refuserPaiement(
            @PathVariable @Min(1) Long paiementId,
            @RequestParam(required = false) String motif) {

        return ResponseEntity.ok(paiementService.refuserPaiement(paiementId, motif));
    }
}
