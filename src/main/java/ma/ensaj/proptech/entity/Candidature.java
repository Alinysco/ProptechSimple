package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/** Structural model only; no submission or decision workflow exposed. */
@Entity @Table(name = "candidatures")
@Getter @Setter @NoArgsConstructor
public class Candidature {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "date_depot", nullable = false)
    private LocalDateTime dateDepot;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30)
    private StatutCandidature statut = StatutCandidature.SOUMISE;
    @Lob
    private String commentaire;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annonce_id", nullable = false)
    private Annonce annonce;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "candidat_id", nullable = false)
    private Utilisateur candidat;
}
