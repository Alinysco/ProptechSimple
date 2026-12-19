package ma.ensaj.proptech.dto.request;
import jakarta.validation.constraints.*;
public record DepotCandidature(@NotNull @Positive Long annonceId,@Size(max=2000) String commentaire) {}
