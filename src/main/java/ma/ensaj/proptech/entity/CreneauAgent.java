package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name = "creneaux_agents")
@Getter @Setter @NoArgsConstructor
public class CreneauAgent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private LocalDateTime debut;
    @Column(nullable = false)
    private LocalDateTime fin;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agent_id", nullable = false)
    private Utilisateur agent;
}
