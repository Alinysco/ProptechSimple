package ma.ensaj.proptech.dto.request;

import jakarta.validation.constraints.*;

public record LoginRequest(

    @NotBlank
    @Email
    @Size(max = 255)
    String email,

    @NotBlank
    String password

) {}