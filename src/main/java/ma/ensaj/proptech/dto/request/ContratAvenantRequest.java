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

public record ContratAvenantRequest(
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

    @NotNull(message = "La date d'effet de l'avenant est obligatoire.")
    LocalDate dateEffet,

    @NotBlank(message = "Le motif de l'avenant est obligatoire.")
    @Size(max = 500, message = "Le motif ne doit pas dépasser 500 caractères.")
    String motif
) {}