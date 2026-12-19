package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(
    name = "identites_externes",
    uniqueConstraints = @UniqueConstraint(
        columnNames = {"issuer", "subject"}
    )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class IdentiteExterne {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 255)
    private String issuer;

    @Column(nullable = false, length = 255)
    private String subject;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;
}