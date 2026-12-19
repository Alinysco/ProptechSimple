package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;

@Entity @Table(name = "equipements")
@Getter @Setter @NoArgsConstructor
public class Equipement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @NotNull @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bien_id", nullable = false)
    private Bien bien;
    @NotBlank @Size(max = 150) @Column(nullable = false, length = 150)
    private String nom;
    @NotBlank @Size(max = 150) @Column(nullable = false, length = 150)
    private String etat;
}
