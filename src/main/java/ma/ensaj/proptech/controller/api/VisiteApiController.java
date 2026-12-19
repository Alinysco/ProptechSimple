package ma.ensaj.proptech.controller.api;

import java.time.LocalDate;
import java.util.List;
import jakarta.validation.Valid;
import ma.ensaj.proptech.entity.StatutVisite;
import ma.ensaj.proptech.dto.request.*;
import ma.ensaj.proptech.dto.response.PlageVisite;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.*;
import ma.ensaj.proptech.service.VisiteService;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/visites") @RequiredArgsConstructor
public class VisiteApiController {
    private final VisiteService visites;

    @GetMapping
    public PageResponse<VisiteResponse> consulter(@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int taille) {
        return PageResponse.from(visites.consulter(page, taille));
    }

    @GetMapping("/{id}")
    public VisiteResponse detail(@PathVariable Long id) { return visites.detail(id); }

    @GetMapping("/disponibilites")
    public List<PlageVisite> disponibilites(@RequestParam Long annonceId,@RequestParam LocalDate jour) {
        return visites.disponibilites(annonceId,jour);
    }
    @PostMapping
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public VisiteResponse demander(@Valid @RequestBody DemandeVisite demande) {return visites.demander(demande);}
    @PostMapping("/{id}/confirmer")
    public VisiteResponse confirmer(@PathVariable Long id) {
        return visites.traiter(id,StatutVisite.CONFIRMEE,null);
    }
    @PostMapping("/{id}/refuser")
    public VisiteResponse refuser(@PathVariable Long id) {
        return visites.traiter(id,StatutVisite.REFUSEE,null);
    }
    @PostMapping("/{id}/annuler")
    public VisiteResponse annuler(@PathVariable Long id) {
        return visites.traiter(id,StatutVisite.ANNULEE,null);
    }
    @PostMapping("/{id}/resultat")
    public VisiteResponse resultat(@PathVariable Long id, @Valid @RequestBody ResultatVisite resultat) {
        return visites.traiter(id,StatutVisite.REALISEE,resultat.resultat());
    }
}
