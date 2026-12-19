package ma.ensaj.proptech.dto.request;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

public record FiltreCatalogue(@Size(max=120) String ville, @Size(max=80) String type,
        @PositiveOrZero @Digits(integer=11, fraction=2) BigDecimal budget,
        @PositiveOrZero @Digits(integer=10, fraction=2) BigDecimal surface,
        @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date) {
    public FiltreCatalogue {
        ville = nettoyer(ville);
        type = nettoyer(type);
    }

    private static String nettoyer(String texte) {
        return texte == null || texte.isBlank() ? null : texte.strip();
    }
}
