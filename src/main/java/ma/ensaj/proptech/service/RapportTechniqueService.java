package ma.ensaj.proptech.service;

import com.mongodb.MongoException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensaj.proptech.document.RapportTechnique;
import ma.ensaj.proptech.dto.outbox.RapportTechniquePayload;
import ma.ensaj.proptech.repository.mongo.RapportTechniqueRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RapportTechniqueService {

    private final RapportTechniqueRepository repository;

    /**
     * Projection idempotente et monotone vers MongoDB (rapports_techniques).
     */
    public void projeterDepuisPayload(String eventId, RapportTechniquePayload payload) {
        if (payload == null || payload.interventionId() == null) {
            throw new IllegalArgumentException("Payload rapport technique invalide");
        }

        Optional<RapportTechnique> memeVersion = repository.findByInterventionIdAndVersion(
                payload.interventionId(), payload.version());
        if (memeVersion.isPresent()) {
            RapportTechnique existant = memeVersion.get();
            if (eventId != null && eventId.equals(existant.getEventId())) {
                return;
            }
            return;
        }

        Optional<RapportTechnique> plusRecent = repository
                .findTopByInterventionIdOrderByVersionDesc(payload.interventionId());
        if (plusRecent.isPresent() && plusRecent.get().getVersion() > payload.version()) {
            log.info("Projection ignoree pour interventionId={} version={} (version {} deja presente)",
                    payload.interventionId(), payload.version(), plusRecent.get().getVersion());
            return;
        }

        RapportTechnique doc = new RapportTechnique();
        doc.setId(identifiantStable(payload.interventionId(), payload.version()));
        doc.setInterventionId(payload.interventionId());
        doc.setVersion(payload.version());
        doc.setCategorie(payload.categorie());
        doc.setObservations(payload.observations());
        doc.setChecklist(payload.checklist() == null ? List.of() : List.copyOf(payload.checklist()));
        doc.setReferencesPieces(payload.referencesPieces() == null
                ? List.of() : List.copyOf(payload.referencesPieces()));
        doc.setDetailsCategorie(payload.detailsCategorie() == null
                ? Map.of() : Map.copyOf(payload.detailsCategorie()));
        doc.setAuteurId(payload.auteurId());
        doc.setEventId(eventId);
        doc.setUpdatedAt(payload.updatedAt() != null
                ? payload.updatedAt() : LocalDateTime.now(ZoneOffset.UTC));

        repository.save(doc);
    }

    public Optional<RapportTechnique> dernierRapport(Long interventionId) {
        try {
            return repository.findTopByInterventionIdOrderByVersionDesc(interventionId);
        } catch (DataAccessException | MongoException e) {
            log.warn("MongoDB indisponible lors de la lecture du rapport pour interventionId={}: {}",
                    interventionId, e.getMessage());
            return Optional.empty();
        }
    }

    public List<RapportTechnique> historiqueRapports(Long interventionId) {
        try {
            return repository.findByInterventionIdOrderByVersionDesc(interventionId);
        } catch (DataAccessException | MongoException e) {
            log.warn("MongoDB indisponible lors de la lecture de l'historique pour interventionId={}: {}",
                    interventionId, e.getMessage());
            return List.of();
        }
    }

    public static String identifiantStable(Long interventionId, int version) {
        return "int-" + interventionId + "-v" + version;
    }
}
