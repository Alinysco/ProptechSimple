package ma.ensaj.proptech.controller.api;

import java.net.URI;
import java.time.LocalDate;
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
public class DisponibiliteApiController {

    private final DisponibiliteService disponibiliteService;

    @PostMapping
    public ResponseEntity<DisponibiliteResponse> create(
            @PathVariable @Min(1) Long bienId,
            @Valid @RequestBody DisponibiliteCreateRequest request) {
        DisponibiliteResponse response = disponibiliteService.create(bienId, request);
        URI location = URI.create("/api/biens/" + bienId + "/disponibilites/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<DisponibiliteResponse> findById(
            @PathVariable @Min(1) Long bienId, @PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(disponibiliteService.findById(bienId, id));
    }

    @GetMapping
    public ResponseEntity<Page<DisponibiliteResponse>> findByBien(
            @PathVariable @Min(1) Long bienId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        PageRequest pageable = PageRequest.of(page, taille, Sort.by("debut", "id").ascending());
        return ResponseEntity.ok(disponibiliteService.findByBien(bienId, pageable));
    }

    @PutMapping("/{id}")
    public ResponseEntity<DisponibiliteResponse> update(
            @PathVariable @Min(1) Long bienId, @PathVariable @Min(1) Long id,
            @Valid @RequestBody DisponibiliteUpdateRequest request) {
        return ResponseEntity.ok(disponibiliteService.update(bienId, id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable @Min(1) Long bienId, @PathVariable @Min(1) Long id) {
        disponibiliteService.delete(bienId, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/verification")
    public ResponseEntity<VerificationDisponibiliteResponse> verifierDisponibilite(
            @PathVariable @Min(1) Long bienId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate debut,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin) {
        return ResponseEntity.ok(disponibiliteService.verifierDisponibilite(bienId, debut, fin));
    }
}
