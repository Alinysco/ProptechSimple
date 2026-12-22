package ma.ensaj.proptech.dto.request;

import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;

public record LoginRequest(

    @NotBlank
    @Email
    @Size(max = 255)
    @Schema(description = "Adresse e-mail du compte local.", example = "gestionnaire@test.ma")
    String email,

    @NotBlank
    @Schema(description = "Mot de passe du compte local.", format = "password", accessMode = Schema.AccessMode.WRITE_ONLY)
    String password

) {}
