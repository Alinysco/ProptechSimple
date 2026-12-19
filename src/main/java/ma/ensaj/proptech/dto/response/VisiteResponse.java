package ma.ensaj.proptech.dto.response;

import java.time.LocalDateTime;
import ma.ensaj.proptech.entity.Annonce;
import ma.ensaj.proptech.entity.StatutVisite;
import ma.ensaj.proptech.entity.Visite;

public record VisiteResponse(Long id, Long annonceId, String titreAnnonce, Long candidatId, LocalDateTime debut,
        LocalDateTime fin, StatutVisite statut, String resultat) {
    public static VisiteResponse depuis(Visite visite) {
        Annonce annonce = visite.getAnnonce();
        return new VisiteResponse(visite.getId(), annonce.getId(), annonce.getTitre(), visite.getCandidat().getId(),
                visite.getDebut(), visite.getFin(), visite.getStatut(), visite.getResultat());
    }
}
