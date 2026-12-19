package ma.ensaj.proptech.dto.response;

import ma.ensaj.proptech.entity.StatutAnnonce;
import java.math.BigDecimal;
import java.time.LocalDate;

public record AnnonceResponse(Long id, String titre, String conditions, BigDecimal loyer,
        BigDecimal charges, LocalDate dateDisponibilite, StatutAnnonce statut,
        BienOptionResponse bien, int completude) { }
