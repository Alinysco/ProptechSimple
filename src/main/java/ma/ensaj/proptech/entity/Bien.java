package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;
import java.math.BigDecimal;

@Entity
@Table(name = "biens")
@Getter @Setter @NoArgsConstructor
public class Bien {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @NotBlank @Size(max = 80)
    @Column(nullable = false, unique = true, length = 80)
    private String reference;
    @NotNull @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proprietaire_id", nullable = false)
    private Utilisateur proprietaire;
    @NotBlank @Size(max = 500) @Column(nullable = false, length = 500)
    private String adresse;
    @NotBlank @Size(max = 120) @Column(nullable = false, length = 120)
    private String ville;
    // Vocabulary remains open to the F1 owner; no undocumented closed list.
    @NotBlank @Size(max = 80) @Column(nullable = false, length = 80)
    private String type;
    @NotNull @Positive @Digits(integer = 10, fraction = 2)
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal surface;
    @Column(nullable = false)
    @Convert(converter = org.hibernate.type.NumericBooleanConverter.class)
    private boolean actif = true;
}
