package ma.ensaj.proptech.dto.response;
import java.time.LocalDateTime;
import ma.ensaj.proptech.entity.*;
public record DossierResponse(Long id, Long annonceId, String titreAnnonce, Long candidatId, LocalDateTime dateDepot,
        StatutCandidature statut, String suivi) {
    public static DossierResponse depuis(Candidature c) {
        return new DossierResponse(c.getId(),c.getAnnonce().getId(),c.getAnnonce().getTitre(),c.getCandidat().getId(),c.getDateDepot(),c.getStatut(),c.getCommentaire());
    }
}
