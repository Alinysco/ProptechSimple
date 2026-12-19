package ma.ensaj.proptech.dto.response;

import ma.ensaj.proptech.entity.StatutPaiement;

public record PaymentCallbackResponse(
    String referenceExterne,
    StatutPaiement statut,
    boolean dejaTraite,
    String message
) {}