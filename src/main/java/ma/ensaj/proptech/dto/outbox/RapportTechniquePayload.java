package ma.ensaj.proptech.dto.outbox;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record RapportTechniquePayload(
    int schemaVersion,
    Long interventionId,
    int version,
    String categorie,
    String observations,
    List<String> checklist,
    List<String> referencesPieces,
    Map<String, Object> detailsCategorie,
    Long auteurId,
    LocalDateTime updatedAt
) {}
