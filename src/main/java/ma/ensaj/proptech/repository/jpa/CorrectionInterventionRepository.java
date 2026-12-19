package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.CorrectionIntervention;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CorrectionInterventionRepository
        extends JpaRepository<CorrectionIntervention, Long> {

    List<CorrectionIntervention> findByInterventionIdOrderByDateCorrectionDesc(
            Long interventionId);
}