package ma.ensaj.proptech.dto.request;

import jakarta.validation.constraints.*;

public record RegisterRequest(

    @NotBlank
    @Email
    @Size(max = 255)
    String email,

    @NotBlank
    @Size(min = 12, max = 64)
    String password

) {}