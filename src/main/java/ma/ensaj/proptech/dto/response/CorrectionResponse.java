package ma.ensaj.proptech.dto.response;

import java.time.LocalDateTime;

public record CorrectionResponse(

    Long id,
    String motif,
    String anciennesValeurs,
    String nouvellesValeurs,
    LocalDateTime dateCorrection,
    String auteurEmail

) {}