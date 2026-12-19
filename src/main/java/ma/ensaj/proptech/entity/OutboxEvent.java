package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "outbox_events")
@Getter
@Setter
@NoArgsConstructor
public class OutboxEvent {

    public static final String AGREGAT_INTERVENTION = "INTERVENTION";
    public static final String AGREGAT_VISITE = "VISITE";
    public static final String AGREGAT_CANDIDATURE = "CANDIDATURE";
    public static final String AGREGAT_CONTRAT = "CONTRAT";
    public static final String AGREGAT_PAIEMENT = "PAIEMENT";
    public static final String TYPE_RAPPORT_SOUMIS = "INTERVENTION.RAPPORT_SOUMIS";
    public static final String TYPE_RAPPORT_CORRIGE = "INTERVENTION.RAPPORT_CORRIGE";

    @Id
    @Column(length = 36, nullable = false)
    private String id;

    @Column(name = "type_evenement", length = 80, nullable = false)
    private String typeEvenement;

    @Column(name = "type_agregat", length = 32, nullable = false)
    private String typeAgregat;

    @Column(name = "agregat_id", nullable = false)
    private Long agregatId;

    @Lob
    @Column(nullable = false)
    private String payload;

    @Column(name = "cree_le", nullable = false)
    private LocalDateTime creeLe;

    @Enumerated(EnumType.STRING)
    @Column(length = 16, nullable = false)
    private StatutOutbox statut = StatutOutbox.PENDING;

    @Column(nullable = false)
    private int tentatives = 0;

    @Column(name = "prochaine_reprise", nullable = false)
    private LocalDateTime prochaineReprise;

    @Column(name = "bail_jusqua")
    private LocalDateTime bailJusqua;

    @Column(name = "jeton_bail", length = 36)
    private String jetonBail;

    @Column(name = "derniere_erreur", length = 1000)
    private String derniereErreur;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (creeLe == null) {
            creeLe = now;
        }
        if (prochaineReprise == null) {
            prochaineReprise = now;
        }
        if (statut == null) {
            statut = StatutOutbox.PENDING;
        }
    }
}
