package ma.ensaj.proptech.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AffectationAgentBienRequest(

    @NotNull
    @Positive
    Long bienId,

    @NotNull
    @Positive
    Long agentId

) {}