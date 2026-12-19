package ma.ensaj.proptech.controller.api;

import java.net.URI;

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
public class BienApiController {

    private final BienService bienService;

    @PostMapping
    public ResponseEntity<BienResponse> create(@Valid @RequestBody BienCreateRequest request) {
        BienResponse response = bienService.create(request);
        return ResponseEntity.created(URI.create("/api/biens/" + response.id())).body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<BienResponse> findById(@PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(bienService.findById(id));
    }

    @GetMapping
    public ResponseEntity<Page<BienResponse>> findAll(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        return ResponseEntity.ok(bienService.findAll(PageRequest.of(page, taille, Sort.by("id").ascending())));
    }

    @GetMapping("/proprietaire/{id}")
    public ResponseEntity<Page<BienResponse>> findByProprietaire(
            @PathVariable @Min(1) Long id,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        return ResponseEntity.ok(
            bienService.findByProprietaire(id, PageRequest.of(page, taille, Sort.by("id").ascending()))
        );
    }

    @PutMapping("/{id}")
    public ResponseEntity<BienResponse> update(
            @PathVariable @Min(1) Long id, @Valid @RequestBody BienUpdateRequest request) {
        return ResponseEntity.ok(bienService.update(id, request));
    }

    // DELETE archive logiquement le bien (actif = false) sans suppression physique.
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> archiver(@PathVariable @Min(1) Long id) {
        bienService.archiver(id);
        return ResponseEntity.noContent().build();
    }
}
