package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/** Provisioned by a trusted F1 administrator, never by a public request. */
@Entity
@Table(name = "affectations_agents_biens", uniqueConstraints =
        @UniqueConstraint(name = "uk_affectation_bien_agent", columnNames = {"bien_id", "agent_id"}))
@Getter @Setter @NoArgsConstructor
public class AffectationAgentBien {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @NotNull @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bien_id", nullable = false)
    private Bien bien;
    @NotNull @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agent_id", nullable = false)
    private Utilisateur agent;
    @Column(nullable = false)
    @Convert(converter = org.hibernate.type.NumericBooleanConverter.class)
    private boolean actif = true;
}
