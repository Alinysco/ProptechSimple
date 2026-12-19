package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Adapted from 6863423: incomplete amounts/dates remain valid for a draft. */
@Entity @Table(name = "annonces")
@Getter @Setter @NoArgsConstructor
public class Annonce {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 255)
    private String titre;
    @Lob
    private String conditions;
    @Column(precision = 12, scale = 2)
    private BigDecimal loyer;
    @Column(precision = 12, scale = 2)
    private BigDecimal charges;
    @Column(name = "date_disponibilite")
    private LocalDate dateDisponibilite;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30)
    private StatutAnnonce statut = StatutAnnonce.BROUILLON;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bien_id", nullable = false)
    private Bien bien;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agent_id", nullable = false)
    private Utilisateur agent;
}
