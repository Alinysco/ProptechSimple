package ma.ensaj.proptech.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import ma.ensaj.proptech.entity.StatutVersionContrat;

public record VersionContratResponse(
    Long id,
    Long contratId,
    Integer numero,
    LocalDate dateDebut,
    LocalDate dateFin,
    BigDecimal loyer,
    BigDecimal charges,
    Integer jourEcheance,
    StatutVersionContrat statut,
    LocalDate dateEffet,
    Long auteurId,
    String auteurEmail,
    String motif,
    LocalDateTime creeLe
) {}