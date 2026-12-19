package ma.ensaj.proptech.repository.mongo;

import ma.ensaj.proptech.document.RapportTechnique;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface RapportTechniqueRepository extends MongoRepository<RapportTechnique, String> {

    Optional<RapportTechnique> findTopByInterventionIdOrderByVersionDesc(Long interventionId);

    Optional<RapportTechnique> findByInterventionIdAndVersion(Long interventionId, int version);

    List<RapportTechnique> findByInterventionIdOrderByVersionDesc(Long interventionId);
}
