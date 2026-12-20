package ma.ensaj.proptech.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensaj.proptech.dto.outbox.RapportTechniquePayload;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutOutbox;
import ma.ensaj.proptech.repository.jpa.OutboxEventRepository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Service transactionnel chargé de traiter un événement Outbox à la fois.
 * Séparé de {@code OutboxSyncWorker} afin que l'annotation {@code @Transactional}
 * passe obligatoirement par le proxy Spring (évite l'auto-invocation).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxProcessorService {

    private static final List<String> AGREGATS_SUPPORTES = List.of(
        OutboxEvent.AGREGAT_INTERVENTION,
        OutboxEvent.AGREGAT_VISITE,
        OutboxEvent.AGREGAT_CANDIDATURE,
        OutboxEvent.AGREGAT_CONTRAT,
        OutboxEvent.AGREGAT_PAIEMENT
    );

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final OutboxEventRepository outboxRepository;
    private final RapportTechniqueService rapportTechniqueService;
    private final EvenementActiviteService evenementActiviteService;
    private final ObjectMapper objectMapper;

    @Value("${app.outbox.max-attempts:5}")
    private int maxTentatives = 5;

    @Value("${app.outbox.lease-seconds:60}")
    private long leaseSecondes = 60;

    @Transactional
    public boolean traiterProchain() {
        Optional<OutboxEvent> reservation = reserverProchainEvenement();
        if (reservation.isEmpty()) {
            return false;
        }

        OutboxEvent event = reservation.get();
        try {
            projeterVersMongo(event);

            event.setStatut(StatutOutbox.DONE);
            event.setBailJusqua(null);
            event.setJetonBail(null);
            event.setDerniereErreur(null);
            outboxRepository.save(event);

            log.info("Outbox synchronisé : eventId={}, agregat={}#{}, type={}",
                event.getId(), event.getTypeAgregat(), event.getAgregatId(), event.getTypeEvenement());
        } catch (Exception ex) {
            int nouvellesTentatives = event.getTentatives() + 1;
            event.setTentatives(nouvellesTentatives);
            event.setBailJusqua(null);
            event.setJetonBail(null);
            event.setDerniereErreur(tronquerErreur(ex.getMessage()));

            if (nouvellesTentatives >= maxTentatives) {
                event.setStatut(StatutOutbox.FAILED);
            } else {
                event.setStatut(StatutOutbox.PENDING);
                // Délai croissant simple : 30s, 60s, 90s, 120s...
                long delaiSecondes = 30L * nouvellesTentatives;
                event.setProchaineReprise(LocalDateTime.now(ZoneOffset.UTC).plusSeconds(delaiSecondes));
            }
            outboxRepository.save(event);

            log.warn("Échec synchronisation outbox eventId={} (tentative {}/{}) : {}",
                event.getId(), nouvellesTentatives, maxTentatives, ex.getMessage());
        }

        return true;
    }

    private Optional<OutboxEvent> reserverProchainEvenement() {
        LocalDateTime maintenant = LocalDateTime.now(ZoneOffset.UTC);
        List<OutboxEvent> candidats = outboxRepository.trouverCandidatsAReserverPourTypes(
            AGREGATS_SUPPORTES, maintenant, PageRequest.of(0, 1)
        );
        if (candidats.isEmpty()) {
            return Optional.empty();
        }

        String eventId = candidats.get(0).getId();
        String jeton = UUID.randomUUID().toString();
        LocalDateTime expirationBail = maintenant.plusSeconds(leaseSecondes);

        int misAJour = outboxRepository.reserverAvecBail(eventId, jeton, expirationBail, maintenant);
        if (misAJour == 0) {
            return Optional.empty();
        }
        return outboxRepository.findById(eventId);
    }

    private void projeterVersMongo(OutboxEvent event) {
        if (OutboxEvent.AGREGAT_INTERVENTION.equals(event.getTypeAgregat())) {
            RapportTechniquePayload payload = objectMapper.readValue(
                event.getPayload(), RapportTechniquePayload.class
            );
            rapportTechniqueService.projeterDepuisPayload(event.getId(), payload);
        } else {
            Map<String, Object> payload = objectMapper.readValue(event.getPayload(), MAP_TYPE);
            evenementActiviteService.projeterDepuisOutbox(
                event.getId(),
                event.getTypeEvenement(),
                event.getTypeAgregat(),
                event.getAgregatId(),
                event.getCreeLe(),
                payload
            );
        }
    }

    private String tronquerErreur(String message) {
        if (message == null || message.isBlank()) {
            return "Erreur inconnue lors de la synchronisation MongoDB.";
        }
        return message.length() > 950 ? message.substring(0, 950) : message;
    }
}
