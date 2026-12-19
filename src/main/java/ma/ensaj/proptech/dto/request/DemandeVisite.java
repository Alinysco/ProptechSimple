package ma.ensaj.proptech.dto.request;

import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import org.springframework.format.annotation.DateTimeFormat;

public record DemandeVisite(@NotNull @Positive Long annonceId,
        @NotNull @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) LocalDateTime debut,
        @NotNull @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) LocalDateTime fin) { }
