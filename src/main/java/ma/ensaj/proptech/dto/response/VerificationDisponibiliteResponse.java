package ma.ensaj.proptech.dto.response;

import java.time.LocalDate;

public record VerificationDisponibiliteResponse(
    Long bienId, LocalDate debut, LocalDate fin, boolean disponible
) {}
