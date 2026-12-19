package ma.ensaj.proptech.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import ma.ensaj.proptech.entity.StatutPaiement;

public record PaiementResponse(
    Long id,
    Long echeanceId,
    BigDecimal montant,
    StatutPaiement statut,
    String referenceExterne,
    String modePaiement,
    String motif,
    LocalDateTime dateVersement,
    LocalDateTime dateConfirmation
) {}