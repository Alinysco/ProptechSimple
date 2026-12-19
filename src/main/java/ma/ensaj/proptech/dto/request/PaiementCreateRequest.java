package ma.ensaj.proptech.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PaiementCreateRequest(
    @NotNull(message = "Le montant du paiement est obligatoire.")
    @Positive(message = "Le montant du paiement doit être strictement positif.")
    @Digits(integer = 10, fraction = 2, message = "Le montant doit avoir au maximum 10 chiffres et 2 décimales.")
    BigDecimal montant,

    @Size(max = 50, message = "Le mode de paiement ne doit pas dépasser 50 caractères.")
    String modePaiement,

    @Size(max = 100, message = "La référence externe ne doit pas dépasser 100 caractères.")
    String referenceExterne,

    @Size(max = 255, message = "Le motif ne doit pas dépasser 255 caractères.")
    String motif
) {}