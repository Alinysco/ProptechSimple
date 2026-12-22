package ma.ensaj.proptech.controller.api;

import java.net.URI;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.AnnonceFormulaire;
import ma.ensaj.proptech.dto.request.FiltreCatalogue;
import ma.ensaj.proptech.dto.response.AnnonceResponse;
import ma.ensaj.proptech.dto.response.PageResponse;
import ma.ensaj.proptech.entity.StatutAnnonce;
import ma.ensaj.proptech.service.AnnonceService;

@RestController
@RequestMapping("/api/annonces")
@RequiredArgsConstructor
@Tag(name = "Annonces", description = "Brouillons et publication par l'agent affecté ; catalogue accessible aux agents et candidats authentifiés.")
public class AnnonceApiController {

    private final AnnonceService annonces;

    @GetMapping
    @Operation(summary = "Lister mes brouillons d'annonces")
    public PageResponse<AnnonceResponse> lister(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        return PageResponse.from(annonces.listerMesBrouillons(page, taille));
    }

    @GetMapping("/mes-annonces")
    @Operation(summary = "Lister mes annonces par statut")
    public PageResponse<AnnonceResponse> mesAnnonces(
            @RequestParam(defaultValue = "BROUILLON") StatutAnnonce statut,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        return PageResponse.from(annonces.listerMesAnnonces(statut, page, taille));
    }

    @GetMapping("/catalogue")
    @Operation(summary = "Rechercher dans le catalogue", description = "Filtres facultatifs : ville, type, budget maximal loyer + charges, surface minimale et date d'entrée.")
    public PageResponse<AnnonceResponse> catalogue(
            @ParameterObject @Valid @ModelAttribute FiltreCatalogue filtre,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        return PageResponse.from(annonces.catalogue(filtre, page, taille));
    }

    @PostMapping("/{id}/desactiver")
    @Operation(summary = "Désactiver une de mes annonces publiées")
    public AnnonceResponse desactiver(@PathVariable Long id) {
        return annonces.desactiver(id);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter une de mes annonces")
    public AnnonceResponse consulter(@PathVariable Long id) {
        return annonces.consulterMonAnnonce(id);
    }

    @PostMapping
    @Operation(summary = "Créer un brouillon d'annonce")
    @ApiResponse(responseCode = "201", description = "Brouillon créé ; URI dans l'en-tête Location.")
    public ResponseEntity<AnnonceResponse> creer(@Valid @RequestBody AnnonceFormulaire formulaire) {
        AnnonceResponse annonce = annonces.creerBrouillon(formulaire);
        return ResponseEntity.created(URI.create("/api/annonces/" + annonce.id())).body(annonce);
    }

    @PostMapping("/{id}/publier")
    @Operation(summary = "Publier un brouillon", description = "Vérifie les champs obligatoires, l'affectation et la disponibilité du bien.")
    public AnnonceResponse publier(@PathVariable Long id) {
        return annonces.publier(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un de mes brouillons")
    public AnnonceResponse modifier(@PathVariable Long id, @Valid @RequestBody AnnonceFormulaire formulaire) {
        return annonces.modifierBrouillon(id, formulaire);
    }
}
