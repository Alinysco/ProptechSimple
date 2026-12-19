package ma.ensaj.proptech.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record ContratCreateRequest(
    @NotBlank(message = "La référence du contrat est obligatoire.")
    @Size(max = 80, message = "La référence ne doit pas dépasser 80 caractères.")
    String reference,

    @NotNull(message = "L'identifiant du bien est obligatoire.")
    @Positive(message = "L'identifiant du bien doit être positif.")
    Long bienId,

    @NotNull(message = "L'identifiant du locataire est obligatoire.")
    @Positive(message = "L'identifiant du locataire doit être positif.")
    Long locataireId,

    @Positive(message = "L'identifiant de la candidature doit être positif.")
    Long candidatureId,

    @NotNull(message = "La date de début est obligatoire.")
    LocalDate dateDebut,

    @NotNull(message = "La date de fin est obligatoire.")
    LocalDate dateFin,

    @NotNull(message = "Le loyer mensuel est obligatoire.")
    @Positive(message = "Le loyer mensuel doit être strictement positif.")
    @Digits(integer = 10, fraction = 2, message = "Le loyer doit avoir au maximum 10 chiffres et 2 décimales.")
    BigDecimal loyer,

    @NotNull(message = "Les charges mensuelles sont obligatoires.")
    @PositiveOrZero(message = "Les charges mensuelles ne peuvent pas être négatives.")
    @Digits(integer = 10, fraction = 2, message = "Les charges doivent avoir au maximum 10 chiffres et 2 décimales.")
    BigDecimal charges,

    @NotNull(message = "Le jour d'échéance est obligatoire.")
    @Min(value = 1, message = "Le jour d'échéance doit être compris entre 1 et 28.")
    @Max(value = 28, message = "Le jour d'échéance doit être compris entre 1 et 28.")
    Integer jourEcheance,

    @Size(max = 500, message = "Le motif ne doit pas dépasser 500 caractères.")
    String motif
) {}