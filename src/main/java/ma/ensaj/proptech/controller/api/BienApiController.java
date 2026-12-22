package ma.ensaj.proptech.controller.api;

import java.net.URI;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.BienCreateRequest;
import ma.ensaj.proptech.dto.request.BienUpdateRequest;
import ma.ensaj.proptech.dto.response.BienResponse;
import ma.ensaj.proptech.service.BienService;

@RestController
@RequestMapping("/api/biens")
@RequiredArgsConstructor
@Tag(name = "Biens", description = "Patrimoine immobilier. Écriture réservée au gestionnaire ; lecture selon les droits sur le bien.")
public class BienApiController {

    private final BienService bienService;

    @PostMapping
    @Operation(summary = "Créer un bien", description = "Gestionnaire uniquement.")
    @ApiResponse(responseCode = "201", description = "Bien créé ; URI dans l'en-tête Location.")
    public ResponseEntity<BienResponse> create(@Valid @RequestBody BienCreateRequest request) {
        BienResponse response = bienService.create(request);
        return ResponseEntity.created(URI.create("/api/biens/" + response.id())).body(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un bien autorisé")
    public ResponseEntity<BienResponse> findById(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(bienService.findById(id));
    }

    @GetMapping
    @Operation(summary = "Lister les biens actifs", description = "Gestionnaire uniquement. Pagination à partir de page=0.")
    public ResponseEntity<Page<BienResponse>> findAll(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        return ResponseEntity.ok(bienService.findAll(PageRequest.of(page, taille, Sort.by("id").ascending())));
    }

    @GetMapping("/proprietaire/{id}")
    @Operation(summary = "Lister les biens actifs d'un propriétaire", description = "Gestionnaire ou propriétaire concerné.")
    public ResponseEntity<Page<BienResponse>> findByProprietaire(
            @PathVariable @Min(1) Long id,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        return ResponseEntity.ok(
            bienService.findByProprietaire(id, PageRequest.of(page, taille, Sort.by("id").ascending()))
        );
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier les caractéristiques d'un bien", description = "Gestionnaire uniquement ; un bien archivé n'est pas modifiable.")
    public ResponseEntity<BienResponse> update(
            @PathVariable @Min(1) Long id, @Valid @RequestBody BienUpdateRequest request) {
        return ResponseEntity.ok(bienService.update(id, request));
    }

    // DELETE archive logiquement le bien (actif = false) sans suppression physique.
    @DeleteMapping("/{id}")
    @Operation(summary = "Archiver un bien", description = "Gestionnaire uniquement. Archivage logique, sans suppression des données ; refus si des opérations actives le bloquent.")
    @ApiResponse(responseCode = "204", description = "Bien archivé.")
    public ResponseEntity<Void> archiver(@PathVariable @Min(1) Long id) {
        bienService.archiver(id);
        return ResponseEntity.noContent().build();
    }
}
