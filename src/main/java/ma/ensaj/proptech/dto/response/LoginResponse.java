package ma.ensaj.proptech.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record LoginResponse(
    @Schema(description = "JWT à copier dans Authorize > bearerAuth, sans préfixe Bearer.")
    String accessToken,
    @Schema(description = "Type du jeton.", example = "Bearer")
    String tokenType,
    @Schema(description = "Durée de validité du jeton, en secondes.", example = "3600")
    long expiresIn

) {}
