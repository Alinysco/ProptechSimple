package ma.ensaj.proptech.dto.response;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record RapportTechniqueResponse(
    int version,
    String categorie,
    String observations,
    List<String> checklist,
    List<String> referencesPieces,
    Map<String, Object> detailsCategorie,
    LocalDateTime updatedAt
) {}
