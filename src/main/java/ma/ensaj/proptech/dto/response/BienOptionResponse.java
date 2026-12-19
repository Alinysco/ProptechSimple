package ma.ensaj.proptech.dto.response;

import java.math.BigDecimal;

public record BienOptionResponse(
    Long id,
    String reference,
    String adresse,
    String ville,
    String type,
    BigDecimal surface
) {
    public BienOptionResponse(Long id, String reference, String adresse) {
        this(id, reference, adresse, null, null, null);
    }
}
