package ma.ensaj.proptech.dto.response;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Indicateurs consolides d'un tableau de bord (F7).
 */
public record IndicateursResponse(

    LocalDate debut,
    LocalDate fin,
    LocalDate calculeLe,

    BigDecimal loyersAttendus,
    BigDecimal revenusConfirmes,
    BigDecimal impayes,
    long echeancesEnRetard,
    BigDecimal resultatNet,

    int nbBiens,
    int nbBiensOccupes,
    int nbBiensVacants,
    int tauxOccupationPct,
    int tauxVacancePct,

    long nbInterventions,
    long nbInterventionsCloturees,
    BigDecimal coutInterventions,

    List<LigneBien> biens,
    List<SerieMensuelle> seriesMensuelles

) {

    public record LigneBien(
        String reference,
        String adresse,
        boolean occupe,
        BigDecimal loyersAttendus,
        BigDecimal revenusConfirmes,
        BigDecimal impayes,
        BigDecimal coutInterventions
    ) {}

    public record SerieMensuelle(
        String mois,
        BigDecimal loyersAttendus,
        BigDecimal revenusConfirmes,
        BigDecimal impayes,
        BigDecimal coutInterventions
    ) {}

    // Pourcentage de loyers confirmes, pour la barre du tableau de bord
    public int pctRevenus() {
        return pourcentage(revenusConfirmes, loyersAttendus);
    }

    public int pctImpayes() {
        return pourcentage(impayes, loyersAttendus);
    }

    private static int pourcentage(BigDecimal part, BigDecimal total) {

        if (total == null || total.signum() <= 0) {
            return 0;
        }

        int valeur = part.multiply(BigDecimal.valueOf(100))
                .divide(total, 0, RoundingMode.HALF_UP)
                .intValue();

        return Math.max(0, Math.min(100, valeur));
    }
}
