package ma.ensaj.proptech.controller.api;

import java.time.LocalDateTime;
import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.CreneauAgentFormulaire;
import ma.ensaj.proptech.dto.response.*;
import ma.ensaj.proptech.service.CreneauAgentService;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/creneaux-agents") @RequiredArgsConstructor
@Tag(name = "Créneaux agents", description = "Disponibilités de l'agent connecté ; rôle AGENT requis.")
public class CreneauAgentApiController {
    private final CreneauAgentService creneaux;

    @GetMapping
    @Operation(summary = "Lister mes créneaux")
    public PageResponse<CreneauAgentResponse> consulter(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        return PageResponse.from(creneaux.consulter(page, taille));
    }

    @GetMapping("/periode")
    @Operation(summary = "Lister mes créneaux sur une période", description = "Dates au format ISO 8601, par exemple 2027-01-15T09:00:00.")
    public List<CreneauAgentResponse> periode(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime debut,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fin) {
        return creneaux.consulterPeriode(debut, fin);
    }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un créneau futur", description = "Le créneau ne doit pas chevaucher un créneau existant de l'agent.")
    public CreneauAgentResponse creer(@Valid @RequestBody CreneauAgentFormulaire formulaire) {
        return creneaux.creer(formulaire);
    }
}
