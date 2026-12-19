package ma.ensaj.proptech.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

public record InterventionResponse(

    Long id,
    String description,
    String rapport,
    LocalDate dateDebut,
    LocalDate dateFin,
    BigDecimal cout,
    String statut,
    Long incidentId,
    String prestataireEmail,
    RapportTechniqueResponse rapportTechnique,
    String syncStatut,
    int syncTentatives,
    String syncErreur,
    String outboxEventId

) {}
