package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;
import java.time.LocalDate;

/** Historical unavailability, with inclusive civil dates; null end means open-ended. */
@Entity @Table(name = "disponibilites")
@Getter @Setter @NoArgsConstructor
public class Disponibilite {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @NotNull @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bien_id", nullable = false)
    private Bien bien;
    @NotNull @Column(nullable = false)
    private LocalDate debut;
    private LocalDate fin;
    @NotBlank @Size(max = 500) @Column(nullable = false, length = 500)
    private String motif;
    @Column(nullable = false)
    @Convert(converter = org.hibernate.type.NumericBooleanConverter.class)
    private boolean bloquante = true;

    @AssertTrue(message = "La fin ne peut pas précéder le début.")
    public boolean isPeriodeOrdonnee() {
        return debut == null || fin == null || !fin.isBefore(debut);
    }
}
