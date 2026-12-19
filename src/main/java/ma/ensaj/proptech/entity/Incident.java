package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.Set;

@Entity
@Table(name = "incidents")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Incident {

    public static final String OUVERT = "OUVERT";
    public static final String EN_COURS = "EN_COURS";
    public static final String RESOLU = "RESOLU";
    public static final String CLOTURE = "CLOTURE";

    public static final Set<String> CATEGORIES = Set.of(
            "PLOMBERIE", "ELECTRICITE", "CHAUFFAGE", "SERRURERIE", "AUTRE");

    public static final Set<String> PRIORITES = Set.of(
            "URGENTE", "NORMALE", "FAIBLE");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(nullable = false, length = 30)
    private String categorie;

    @Column(nullable = false, length = 20)
    private String priorite;

    @Column(nullable = false, length = 20)
    private String statut = OUVERT;

    @Column(name = "date_signalement", nullable = false)
    private LocalDateTime dateSignalement;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bien_id", nullable = false)
    private Bien bien;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "locataire_id", nullable = false)
    private Utilisateur locataire;
}