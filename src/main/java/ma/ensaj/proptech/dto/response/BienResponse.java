package ma.ensaj.proptech.dto.response;

import java.math.BigDecimal;

public record BienResponse(

    Long id,
    String reference,
    String adresse,
    String ville,
    String type,
    BigDecimal surface,
    Long proprietaireId,
    boolean actif

) {}