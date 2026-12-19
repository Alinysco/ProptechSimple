package ma.ensaj.proptech.repository.mongo;

import ma.ensaj.proptech.document.EvenementActivite;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface EvenementActiviteRepository extends MongoRepository<EvenementActivite, String> {

    Optional<EvenementActivite> findByEventId(String eventId);

    List<EvenementActivite> findByTypeAgregatAndAggregateIdOrderByDateDesc(
            String typeAgregat, Long aggregateId);
}
