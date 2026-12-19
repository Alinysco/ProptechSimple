package ma.ensaj.proptech.dto.request;

import java.time.LocalDate;
import jakarta.validation.constraints.*;

public record DisponibiliteCreateRequest(
    @NotNull(message = "La date de début est obligatoire") LocalDate debut,
    LocalDate fin,
    @NotBlank(message = "Le motif est obligatoire") @Size(max = 500) String motif,
    @NotNull(message = "Le caractère bloquant est obligatoire") Boolean bloquante
) {
    @AssertTrue(message = "La date de fin doit être supérieure ou égale à la date de début")
    public boolean isPeriodeValide() {
        return debut == null || fin == null || !fin.isBefore(debut);
    }
}
