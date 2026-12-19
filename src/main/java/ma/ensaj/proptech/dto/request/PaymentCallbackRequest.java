package ma.ensaj.proptech.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import ma.ensaj.proptech.entity.StatutPaiement;

public record PaymentCallbackRequest(
    @NotBlank(message = "La référence externe est obligatoire.")
    @Size(max = 100, message = "La référence externe ne doit pas dépasser 100 caractères.")
    String referenceExterne,

    @NotNull(message = "L'identifiant de l'échéance est obligatoire.")
    Long echeanceId,

    @NotNull(message = "Le montant est obligatoire.")
    @Positive(message = "Le montant doit être strictement positif.")
    BigDecimal montant,

    @NotNull(message = "Le statut du paiement est obligatoire.")
    StatutPaiement statut,

    @Size(max = 255, message = "Le motif ne doit pas dépasser 255 caractères.")
    String motif
) {}