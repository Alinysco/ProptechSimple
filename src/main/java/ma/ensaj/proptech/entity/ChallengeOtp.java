package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "challenges_otp")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ChallengeOtp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 255)
    private String hash;

    @Column(nullable = false)
    private LocalDateTime expiration;

    @Column(nullable = false)
    private int tentatives = 0;

    @Column(nullable = false)
    @Convert(converter = org.hibernate.type.NumericBooleanConverter.class)
    private boolean utilise = false;

    @Column(nullable = false, length = 100)
    private String action;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;
    
    @Column(name = "version_contrat_id")
    private Long versionContratId;

    @Column(name = "cree_le", nullable = false)
    private LocalDateTime creeLe;
}
