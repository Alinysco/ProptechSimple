package ma.ensaj.proptech.dto.request;

import java.time.LocalDate;
import jakarta.validation.constraints.*;

public record VerificationDisponibiliteForm(@NotNull LocalDate debut, LocalDate fin) {
    @AssertTrue(message = "La fin doit être postérieure ou égale au début")
    public boolean isPeriodeValide() { return debut == null || fin == null || !fin.isBefore(debut); }
}
