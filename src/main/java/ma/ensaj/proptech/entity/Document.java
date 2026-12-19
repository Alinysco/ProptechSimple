package ma.ensaj.proptech.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;
import java.time.LocalDateTime;

/** Private metadata only. Never serialize this entity or expose cleStockage. */
@Entity @Table(name = "documents")
@Getter @Setter @NoArgsConstructor
public class Document {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @NotNull @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteur_id", nullable = false)
    private Utilisateur auteur;
    @NotNull @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30)
    private ContexteDocument contexte;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bien_id")
    private Bien bien;
    // Scalar FK by design: F1 has no compile-time dependency on the F3 entity.
    // V5 forbids this context; V6 adds the FK and enables it.
    @Column(name = "candidature_id")
    private Long candidatureId;
    @NotBlank @Size(max = 255) @Column(name = "nom_original", nullable = false, length = 255)
    private String nomOriginal;
    @NotBlank @Size(max = 500) @Column(name = "cle_stockage", nullable = false, unique = true, length = 500)
    private String cleStockage;
    @NotBlank @Size(max = 150) @Column(name = "type_contenu", nullable = false, length = 150)
    private String typeContenu;
    @PositiveOrZero @Column(name = "taille_octets", nullable = false)
    private long tailleOctets;
    @NotNull @Column(name = "cree_le", nullable = false)
    private LocalDateTime creeLe;

    @AssertTrue(message = "Un document doit avoir exactement un contexte métier.")
    public boolean isContexteCoherent() {
        return contexte == ContexteDocument.BIEN && bien != null && candidatureId == null
                || contexte == ContexteDocument.CANDIDATURE && bien == null
                && candidatureId != null && candidatureId > 0;
    }
}
