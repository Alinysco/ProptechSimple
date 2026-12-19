package ma.ensaj.proptech.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Le bien est toujours obtenu depuis le chemin, jamais depuis un champ caché. */
public record AffectationForm(@NotNull @Positive Long agentId) {}
