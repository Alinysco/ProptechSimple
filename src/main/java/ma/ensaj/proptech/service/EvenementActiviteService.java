package ma.ensaj.proptech.service;

import com.mongodb.MongoException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensaj.proptech.document.EvenementActivite;
import ma.ensaj.proptech.repository.mongo.EvenementActiviteRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class EvenementActiviteService {

    private final EvenementActiviteRepository repository;

    /**
     * Projection idempotente vers MongoDB (evenements_activite) pour VISITE et CANDIDATURE.
     */
    public void projeterDepuisOutbox(
            String eventId,
            String typeEvenement,
            String typeAgregat,
            Long aggregateId,
            LocalDateTime date,
            Map<String, Object> payload) {

        if (eventId == null || eventId.isBlank()
                || typeEvenement == null || typeEvenement.isBlank()
                || typeAgregat == null || typeAgregat.isBlank()
                || aggregateId == null
                || payload == null) {
            throw new IllegalArgumentException("Evenement outbox d'activite invalide");
        }

        if (repository.findByEventId(eventId).isPresent()) {
            return;
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int version = extraireVersion(payload.get("schemaVersion"));

        EvenementActivite doc = new EvenementActivite();
        doc.setId(eventId);
        doc.setEventId(eventId);
        doc.setType(typeEvenement);
        doc.setTypeAgregat(typeAgregat);
        doc.setAggregateId(aggregateId);
        doc.setDate(date != null ? date : now);
        doc.setPayload(Collections.unmodifiableMap(new LinkedHashMap<>(payload)));
        doc.setVersion(version);
        doc.setUpdatedAt(now);

        repository.save(doc);
    }

    public List<EvenementActivite> historique(String typeAgregat, Long aggregateId) {
        try {
            return repository.findByTypeAgregatAndAggregateIdOrderByDateDesc(typeAgregat, aggregateId);
        } catch (DataAccessException | MongoException e) {
            log.warn("MongoDB indisponible lors de la lecture des evenements typeAgregat={} aggregateId={}: {}",
                    typeAgregat, aggregateId, e.getMessage());
            return List.of();
        }
    }

    private int extraireVersion(Object schemaVersion) {
        if (schemaVersion instanceof Number n) {
            return n.intValue();
        }
        return 1;
    }
}
