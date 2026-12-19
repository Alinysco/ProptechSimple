package ma.ensaj.proptech.dto.response;

import java.time.LocalDateTime;

public record IncidentResponse(

    Long id,
    String description,
    String categorie,
    String priorite,
    String statut,
    LocalDateTime dateSignalement,
    Long bienId,
    String bienReference,
    String locataireEmail

) {}