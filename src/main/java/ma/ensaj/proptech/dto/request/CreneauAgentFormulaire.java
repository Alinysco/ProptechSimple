package ma.ensaj.proptech.dto.request;

import jakarta.validation.constraints.*;
import lombok.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Getter @Setter
public class CreneauAgentFormulaire {
    @NotNull(message = "Le début est obligatoire.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime debut;
    @NotNull(message = "La fin est obligatoire.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime fin;

    @AssertTrue(message = "Le début doit précéder la fin.")
    public boolean isPeriodeOrdonnee() {
        return debut == null || fin == null || debut.isBefore(fin);
    }
}
