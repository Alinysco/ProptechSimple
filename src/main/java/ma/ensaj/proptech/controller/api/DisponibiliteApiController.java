package ma.ensaj.proptech.controller.api;

import java.net.URI;
import java.time.LocalDate;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import ma.ensaj.proptech.service.DisponibiliteService;
import ma.ensaj.proptech.dto.request.DisponibiliteCreateRequest;
import ma.ensaj.proptech.dto.request.DisponibiliteUpdateRequest;
import ma.ensaj.proptech.dto.response.DisponibiliteResponse;
import ma.ensaj.proptech.dto.response.VerificationDisponibiliteResponse;

@RestController
@RequestMapping("/api/biens/{bienId}/disponibilites")
@RequiredArgsConstructor
@Tag(name = "Disponibilités", description = "Périodes d'indisponibilité d'un bien. Écriture par le gestionnaire ; consultation selon les droits sur le bien.")
public class DisponibiliteApiController {

    private final DisponibiliteService disponibiliteService;

    @PostMapping
    @Operation(summary = "Créer une période d'indisponibilité")
    @ApiResponse(responseCode = "201", description = "Période créée ; URI dans l'en-tête Location.")
    public ResponseEntity<DisponibiliteResponse> create(
            @PathVariable @Min(1) Long bienId,
            @Valid @RequestBody DisponibiliteCreateRequest request) {
        DisponibiliteResponse response = disponibiliteService.create(bienId, request);
        URI location = URI.create("/api/biens/" + bienId + "/disponibilites/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter une période")
    public ResponseEntity<DisponibiliteResponse> findById(
            @PathVariable @Min(1) Long bienId, @PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(disponibiliteService.findById(bienId, id));
    }

    @GetMapping
    @Operation(summary = "Lister les périodes d'un bien")
    public ResponseEntity<Page<DisponibiliteResponse>> findByBien(
            @PathVariable @Min(1) Long bienId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        PageRequest pageable = PageRequest.of(page, taille, Sort.by("debut", "id").ascending());
        return ResponseEntity.ok(disponibiliteService.findByBien(bienId, pageable));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier une période")
    public ResponseEntity<DisponibiliteResponse> update(
            @PathVariable @Min(1) Long bienId, @PathVariable @Min(1) Long id,
            @Valid @RequestBody DisponibiliteUpdateRequest request) {
        return ResponseEntity.ok(disponibiliteService.update(bienId, id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une période")
    @ApiResponse(responseCode = "204", description = "Période supprimée.")
    public ResponseEntity<Void> delete(
            @PathVariable @Min(1) Long bienId, @PathVariable @Min(1) Long id) {
        disponibiliteService.delete(bienId, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/verification")
    @Operation(summary = "Vérifier la disponibilité d'un bien", description = "Dates au format YYYY-MM-DD ; fin facultative.")
    public ResponseEntity<VerificationDisponibiliteResponse> verifierDisponibilite(
            @PathVariable @Min(1) Long bienId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate debut,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin) {
        return ResponseEntity.ok(disponibiliteService.verifierDisponibilite(bienId, debut, fin));
    }
}
