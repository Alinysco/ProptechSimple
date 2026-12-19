package ma.ensaj.proptech.dto.request;
import jakarta.validation.constraints.*;
public record ResultatVisite(@NotBlank @Size(max=10000) String resultat) { }
