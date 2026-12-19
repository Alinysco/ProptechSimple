package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/** Structural model only: confirmation/C2 remains the responsibility of member 2. */
@Entity @Table(name = "visites")
@Getter @Setter @NoArgsConstructor
public class Visite {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private LocalDateTime debut;
    @Column(nullable = false)
    private LocalDateTime fin;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30)
    private StatutVisite statut = StatutVisite.DEMANDEE;
    @Lob
    private String resultat;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annonce_id", nullable = false)
    private Annonce annonce;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "candidat_id", nullable = false)
    private Utilisateur candidat;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agent_id", nullable = false)
    private Utilisateur agent;
}
