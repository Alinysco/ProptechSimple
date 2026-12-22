package ma.ensaj.proptech.controller.api;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.*;
import ma.ensaj.proptech.dto.response.*;
import ma.ensaj.proptech.service.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

@RestController @RequestMapping("/api/candidatures") @RequiredArgsConstructor
@Tag(name = "Candidatures", description = "Dossiers et pièces accessibles uniquement au candidat concerné et à l'agent autorisé.")
public class CandidatureApiController {
    private final CandidatureService dossiers;
    private final PieceCandidatureService pieces;
    @Operation(summary = "Lister mes dossiers autorisés")
    @GetMapping public PageResponse<DossierResponse> liste(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int taille){
        return PageResponse.from(dossiers.consulter(page,taille));
    }
    @Operation(summary = "Consulter un dossier autorisé")
    @GetMapping("/{id}") public DossierResponse detail(@PathVariable Long id){return dossiers.detail(id);}
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Déposer une candidature", description = "Candidat uniquement ; un seul dossier par candidat et annonce.")
    public DossierResponse deposer(@Valid @RequestBody DepotCandidature f){return dossiers.deposer(f);}
    @PostMapping("/{id}/decision")
    @Operation(summary = "Changer le statut d'une candidature", description = "Agent autorisé uniquement. SOUMISE → EN_ETUDE → ACCEPTEE ou REFUSEE.")
    public DossierResponse decider(@PathVariable Long id,@Valid @RequestBody DecisionCandidature f){return dossiers.decider(id,f);}
    @Operation(summary = "Lister les justificatifs d'un dossier")
    @GetMapping("/{id}/pieces") public List<PieceResponse> listePieces(@PathVariable Long id){return pieces.liste(id);}
    @PostMapping(value="/{id}/pieces",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ajouter un justificatif PDF", description = "Candidat concerné uniquement. Champ multipart fichier, 1 Mo maximum ; dossier soumis ou en étude.")
    public PieceResponse ajouter(@PathVariable Long id,@RequestParam MultipartFile fichier){return pieces.ajouter(id,fichier);}
    @Operation(summary = "Télécharger un justificatif privé")
    @ApiResponse(responseCode = "200", description = "PDF en pièce jointe, sans mise en cache.",
        content = @Content(mediaType = "application/octet-stream", schema = @Schema(type = "string", format = "binary")))
    @GetMapping("/{id}/pieces/{piece}") public ResponseEntity<byte[]> telecharger(@PathVariable Long id,@PathVariable Long piece){return pieces.telecharger(id,piece);}
}
