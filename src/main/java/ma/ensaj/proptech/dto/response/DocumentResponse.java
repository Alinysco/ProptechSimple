package ma.ensaj.proptech.dto.response;

import java.time.LocalDateTime;

public record DocumentResponse(

    Long id,

    Long bienId,

    Long auteurId,

    String auteurEmail,

    String nomOriginal,

    String typeContenu,

    Long tailleOctets,

    LocalDateTime creeLe,

    String downloadUrl

) {}
