
package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "corrections_intervention")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CorrectionIntervention {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 500)
    private String motif;

    @Lob
    @Column(name = "anciennes_valeurs", nullable = false)
    private String anciennesValeurs;

    @Lob
    @Column(name = "nouvelles_valeurs", nullable = false)
    private String nouvellesValeurs;

    @Column(name = "date_correction", nullable = false)
    private LocalDateTime dateCorrection;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteur_id", nullable = false)
    private Utilisateur auteur;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "intervention_id", nullable = false)
    private Intervention intervention;
}