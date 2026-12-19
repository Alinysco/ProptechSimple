package ma.ensaj.proptech.dto.request;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record BienCreateRequest(

    @NotBlank
    @Size(max = 80)
    String reference,

    @NotBlank
    @Size(max = 500)
    String adresse,

    @NotBlank
    @Size(max = 120)
    String ville,

    @NotBlank
    @Size(max = 80)
    String type,

    @NotNull
    @Positive
    @Digits(integer = 10, fraction = 2)
    BigDecimal surface,

    @NotNull
    @Positive
    Long proprietaireId

) {}