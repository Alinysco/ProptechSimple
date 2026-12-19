package ma.ensaj.proptech.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Pattern;

public record OtpVerificationRequest(

    @NotNull
    @Positive
    Long challengeId,

    @NotBlank
    @Pattern(regexp = "[0-9]{6}")
    String code

) {}