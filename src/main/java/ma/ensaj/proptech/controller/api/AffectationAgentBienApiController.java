package ma.ensaj.proptech.controller.api;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import ma.ensaj.proptech.dto.request.AffectationAgentBienRequest;
import ma.ensaj.proptech.dto.response.AffectationAgentBienResponse;
import ma.ensaj.proptech.service.AffectationAgentBienService;

@RestController
@RequestMapping("/api/affectations")
@RequiredArgsConstructor
public class AffectationAgentBienApiController {

    private final AffectationAgentBienService affectationService;

    @PostMapping
    public ResponseEntity<AffectationAgentBienResponse> affecter(@Valid @RequestBody AffectationAgentBienRequest request) {
        return ResponseEntity.ok(affectationService.affecter(request));
    }

    @DeleteMapping("/{bienId}/{agentId}")
    public ResponseEntity<Void> desaffecter(@PathVariable @Min(1) Long bienId, @PathVariable @Min(1) Long agentId) {
        affectationService.desaffecter(bienId, agentId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/bien/{bienId}")
    public ResponseEntity<Page<AffectationAgentBienResponse>> findByBien(
            @PathVariable @Min(1) Long bienId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        return ResponseEntity.ok(affectationService.findByBien(bienId, PageRequest.of(page, taille, Sort.by("id").ascending())));
    }

    @GetMapping("/agent/{agentId}")
    public ResponseEntity<Page<AffectationAgentBienResponse>> findByAgent(
            @PathVariable @Min(1) Long agentId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        return ResponseEntity.ok(affectationService.findByAgent(agentId, PageRequest.of(page, taille, Sort.by("id").ascending())));
    }

    @GetMapping("/bien/{bienId}/historique")
    public ResponseEntity<Page<AffectationAgentBienResponse>> findHistoriqueByBien(
            @PathVariable @Min(1) Long bienId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        return ResponseEntity.ok(
            affectationService.findHistoriqueByBien(bienId, PageRequest.of(page, taille, Sort.by("id").ascending()))
        );
    }
}
