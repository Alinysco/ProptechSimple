package ma.ensaj.proptech.controller.api;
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
public class CandidatureApiController {
    private final CandidatureService dossiers;
    private final PieceCandidatureService pieces;
    @GetMapping public PageResponse<DossierResponse> liste(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int taille){
        return PageResponse.from(dossiers.consulter(page,taille));
    }
    @GetMapping("/{id}") public DossierResponse detail(@PathVariable Long id){return dossiers.detail(id);}
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public DossierResponse deposer(@Valid @RequestBody DepotCandidature f){return dossiers.deposer(f);}
    @PostMapping("/{id}/decision")
    public DossierResponse decider(@PathVariable Long id,@Valid @RequestBody DecisionCandidature f){return dossiers.decider(id,f);}
    @GetMapping("/{id}/pieces") public List<PieceResponse> listePieces(@PathVariable Long id){return pieces.liste(id);}
    @PostMapping(value="/{id}/pieces",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.CREATED)
    public PieceResponse ajouter(@PathVariable Long id,@RequestParam MultipartFile fichier){return pieces.ajouter(id,fichier);}
    @GetMapping("/{id}/pieces/{piece}") public ResponseEntity<byte[]> telecharger(@PathVariable Long id,@PathVariable Long piece){return pieces.telecharger(id,piece);}
}
