package ma.ensaj.proptech.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record EcheanceResponse(
    Long id,
    Long contratId,
    String contratReference,
    String periode,
    BigDecimal montant,
    LocalDate dateLimite,
    BigDecimal totalConfirme,
    BigDecimal soldeRestant,
    boolean soldee,
    boolean enRetard,
    List<PaiementResponse> paiements
) {}