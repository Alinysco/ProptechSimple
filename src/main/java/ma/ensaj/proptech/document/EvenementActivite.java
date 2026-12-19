package ma.ensaj.proptech.document;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Projection MongoDB des evenements d'activite (visites, candidatures) via Outbox.
 */
@Document(collection = "evenements_activite")
@CompoundIndex(
    name = "idx_evenements_activite_agregat_date",
    def = "{'typeAgregat': 1, 'aggregateId': 1, 'date': -1}"
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class EvenementActivite {

    @Id
    private String id;

    @Indexed(unique = true)
    private String eventId;

    private String type;

    private String typeAgregat;

    private Long aggregateId;

    private LocalDateTime date;

    private Map<String, Object> payload;

    private int version;

    private LocalDateTime updatedAt;
}
