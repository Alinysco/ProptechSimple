package ma.ensaj.proptech.document;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Projection MongoDB du rapport technique d'une intervention (F6).
 * L'identifiant metier stable pour l'upsert est (interventionId, version).
 */
@Document(collection = "rapports_techniques")
@CompoundIndex(
    name = "uk_rapport_intervention_version",
    def = "{'interventionId': 1, 'version': 1}",
    unique = true
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RapportTechnique {

    @Id
    private String id;

    private Long interventionId;

    private int version;

    private String categorie;

    private String observations;

    private List<String> checklist;

    private List<String> referencesPieces;

    private Map<String, Object> detailsCategorie;

    private Long auteurId;

    private String eventId;

    private LocalDateTime updatedAt;
}
