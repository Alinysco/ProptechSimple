package ma.ensaj.proptech.dto.response;

import java.time.LocalDate;

public record DisponibiliteResponse(
    Long id, Long bienId, LocalDate debut, LocalDate fin, String motif, boolean bloquante
) {}
