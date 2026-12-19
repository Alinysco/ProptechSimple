package ma.ensaj.proptech.dto.response;

import java.time.LocalDateTime;

import ma.ensaj.proptech.entity.StatutContrat;

public record ContratResponse(
    Long id,
    String reference,
    StatutContrat statut,
    Long bienId,
    String bienReference,
    Long locataireId,
    String locataireEmail,
    Long gestionnaireId,
    String gestionnaireEmail,
    Long candidatureId,
    LocalDateTime creeLe,
    VersionContratResponse versionCourante
) {}