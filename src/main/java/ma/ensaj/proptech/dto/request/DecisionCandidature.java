package ma.ensaj.proptech.dto.request;
import jakarta.validation.constraints.*;
import ma.ensaj.proptech.entity.StatutCandidature;
public record DecisionCandidature(@NotNull StatutCandidature statut,@Size(max=2000) String commentaire) {}
