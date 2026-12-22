package ma.ensaj.proptech.controller.api;

import java.time.LocalDate;
import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ma.ensaj.proptech.entity.StatutVisite;
import ma.ensaj.proptech.dto.request.*;
import ma.ensaj.proptech.dto.response.PlageVisite;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.*;
import ma.ensaj.proptech.service.VisiteService;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/visites") @RequiredArgsConstructor
@Tag(name = "Visites", description = "Le candidat gère ses demandes ; l'agent affecté traite les visites et renseigne leurs résultats.")
public class VisiteApiController {
    private final VisiteService visites;

    @GetMapping
    @Operation(summary = "Lister mes visites autorisées")
    public PageResponse<VisiteResponse> consulter(@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int taille) {
        return PageResponse.from(visites.consulter(page, taille));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter une visite autorisée")
    public VisiteResponse detail(@PathVariable Long id) { return visites.detail(id); }

    @GetMapping("/disponibilites")
    @Operation(summary = "Consulter les plages libres d'une annonce", description = "Candidat uniquement. jour au format YYYY-MM-DD.")
    public List<PlageVisite> disponibilites(@RequestParam Long annonceId,@RequestParam LocalDate jour) {
        return visites.disponibilites(annonceId,jour);
    }
    @PostMapping
    @Operation(summary = "Demander une visite", description = "Candidat uniquement ; intervalle futur inclus dans un créneau de l'agent.")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public VisiteResponse demander(@Valid @RequestBody DemandeVisite demande) {return visites.demander(demande);}
    @PostMapping("/{id}/confirmer")
    @Operation(summary = "Confirmer une demande de visite", description = "Agent affecté uniquement ; contrôle des conflits sur le bien et l'agent sous verrous Oracle.")
    public VisiteResponse confirmer(@PathVariable Long id) {
        return visites.traiter(id,StatutVisite.CONFIRMEE,null);
    }
    @PostMapping("/{id}/refuser")
    @Operation(summary = "Refuser une demande de visite", description = "Agent affecté uniquement.")
    public VisiteResponse refuser(@PathVariable Long id) {
        return visites.traiter(id,StatutVisite.REFUSEE,null);
    }
    @PostMapping("/{id}/annuler")
    @Operation(summary = "Annuler une visite avant son début", description = "Candidat concerné ou agent affecté ; visite demandée ou confirmée.")
    public VisiteResponse annuler(@PathVariable Long id) {
        return visites.traiter(id,StatutVisite.ANNULEE,null);
    }
    @PostMapping("/{id}/resultat")
    @Operation(summary = "Enregistrer le résultat d'une visite réalisée", description = "Agent affecté uniquement ; la visite doit être confirmée et son heure de fin passée.")
    public VisiteResponse resultat(@PathVariable Long id, @Valid @RequestBody ResultatVisite resultat) {
        return visites.traiter(id,StatutVisite.REALISEE,resultat.resultat());
    }
}
