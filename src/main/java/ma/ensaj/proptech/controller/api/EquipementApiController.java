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
import ma.ensaj.proptech.dto.request.EquipementCreateRequest;
import ma.ensaj.proptech.dto.request.EquipementUpdateRequest;
import ma.ensaj.proptech.dto.response.EquipementResponse;
import ma.ensaj.proptech.service.EquipementService;

@RestController
@RequestMapping("/api/biens/{bienId}/equipements")
@RequiredArgsConstructor
public class EquipementApiController {

    private final EquipementService equipementService;

    @PostMapping
    public ResponseEntity<EquipementResponse> create(
            @PathVariable @Min(1) Long bienId, @Valid @RequestBody EquipementCreateRequest request) {
        EquipementResponse response = equipementService.create(bienId, request);
        return ResponseEntity.created(URI.create("/api/biens/" + bienId + "/equipements/" + response.id())).body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<EquipementResponse> findById(
            @PathVariable @Min(1) Long bienId, @PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(equipementService.findById(bienId, id));
    }

    @GetMapping
    public ResponseEntity<Page<EquipementResponse>> findByBien(
            @PathVariable @Min(1) Long bienId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        return ResponseEntity.ok(
            equipementService.findByBien(bienId, PageRequest.of(page, taille, Sort.by("id").ascending()))
        );
    }

    @PutMapping("/{id}")
    public ResponseEntity<EquipementResponse> update(
            @PathVariable @Min(1) Long bienId,
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody EquipementUpdateRequest request) {
        return ResponseEntity.ok(equipementService.update(bienId, id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable @Min(1) Long bienId, @PathVariable @Min(1) Long id) {
        equipementService.delete(bienId, id);
        return ResponseEntity.noContent().build();
    }
}
