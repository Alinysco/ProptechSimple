package ma.ensaj.proptech.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.outbox.RapportTechniquePayload;
import ma.ensaj.proptech.entity.Intervention;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutOutbox;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.repository.jpa.OutboxEventRepository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Service unique pour le pattern Transactional Outbox (Oracle -> MongoDB).
 *
 * Tous les modules (F3 Visites/Candidatures, F4 Contrats, F5 Paiements, F6 Maintenance)
 * passent par ce service unique au lieu d'avoir chacun leur propre producteur.
 *
 * {@code Propagation.MANDATORY} garantit que l'événement est toujours enregistré dans
 * la même transaction Oracle que la modification métier.
 */
@Service
@RequiredArgsConstructor
public class OutboxService {

    private final OutboxEventRepository outboxRepository;
    private final ObjectMapper objectMapper;

    /** Enregistre un événement générique (Contrat, Paiement, Visite, Candidature) dans outbox_events. */
    @Transactional(propagation = Propagation.MANDATORY)
    public OutboxEvent publier(String typeEvenement, String typeAgregat, Long agregatId, Map<String, Object> payload) {
        if (typeEvenement == null || typeEvenement.isBlank()
                || typeAgregat == null || typeAgregat.isBlank()
                || agregatId == null) {
            throw new IllegalArgumentException("Les paramètres de l'événement outbox sont obligatoires.");
        }

        Map<String, Object> contenu = new LinkedHashMap<>();
        contenu.put("schemaVersion", 1);
        if (payload != null) {
            contenu.putAll(payload);
        }

        return sauvegarder(typeEvenement.trim(), typeAgregat.trim(), agregatId, serialiserJson(contenu));
    }

    /** Enregistre une transition de statut pour Visite ou Candidature (F3). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publierTransitionF3(String agregat, Long agregatId, Long annonceId, Enum<?> avant, Enum<?> apres) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("annonceId", annonceId);
        payload.put("ancienStatut", avant == null ? null : avant.name());
        payload.put("nouveauStatut", apres.name());
        publier(agregat + "." + apres.name(), agregat, agregatId, payload);
    }

    /** Enregistre un rapport technique d'intervention (F6) et retourne son numéro de version. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int publierRapportTechnique(
            Intervention intervention,
            Long auteurId,
            String typeEvenement,
            String observations,
            List<String> checklist,
            List<String> referencesPieces,
            Map<String, Object> detailsCategorie) {

        int version = (int) outboxRepository.countByTypeAgregatAndAgregatId(
            OutboxEvent.AGREGAT_INTERVENTION, intervention.getId()
        ) + 1;

        LocalDateTime maintenant = LocalDateTime.now(ZoneOffset.UTC);
        RapportTechniquePayload payload = new RapportTechniquePayload(
            1,
            intervention.getId(),
            version,
            intervention.getIncident().getCategorie(),
            observations,
            checklist == null ? List.of() : checklist,
            referencesPieces == null ? List.of() : referencesPieces,
            detailsCategorie == null ? Map.of() : detailsCategorie,
            auteurId,
            maintenant
        );

        sauvegarder(typeEvenement, OutboxEvent.AGREGAT_INTERVENTION, intervention.getId(), serialiserJson(payload));
        return version;
    }

    /** Retourne le dernier événement Outbox connu pour un agrégat (utile pour afficher l'état de synchro). */
    public Optional<OutboxEvent> dernierEvenement(String typeAgregat, Long agregatId) {
        return outboxRepository.findTopByTypeAgregatAndAgregatIdOrderByCreeLeDesc(typeAgregat, agregatId);
    }

    /** Relance manuellement un événement en échec (FAILED) pour qu'il soit repris par le worker. */
    @Transactional
    public OutboxEvent relancer(String typeAgregat, Long agregatId) {
        OutboxEvent event = outboxRepository
            .findTopByTypeAgregatAndAgregatIdOrderByCreeLeDesc(typeAgregat, agregatId)
            .orElseThrow(() -> BusinessException.conflict("Aucun événement à relancer."));

        if (event.getStatut() == StatutOutbox.DONE) {
            throw BusinessException.conflict("Cet événement est déjà synchronisé.");
        }
        if (event.getStatut() == StatutOutbox.PROCESSING) {
            throw BusinessException.conflict("Une synchronisation est déjà en cours.");
        }

        event.setStatut(StatutOutbox.PENDING);
        event.setTentatives(0);
        event.setProchaineReprise(LocalDateTime.now(ZoneOffset.UTC));
        event.setBailJusqua(null);
        event.setJetonBail(null);
        event.setDerniereErreur(null);

        return outboxRepository.save(event);
    }

    private OutboxEvent sauvegarder(String typeEvenement, String typeAgregat, Long agregatId, String json) {
        LocalDateTime maintenant = LocalDateTime.now(ZoneOffset.UTC);

        OutboxEvent event = new OutboxEvent();
        event.setId(UUID.randomUUID().toString());
        event.setTypeEvenement(typeEvenement);
        event.setTypeAgregat(typeAgregat);
        event.setAgregatId(agregatId);
        event.setPayload(json);
        event.setCreeLe(maintenant);
        event.setStatut(StatutOutbox.PENDING);
        event.setTentatives(0);
        event.setProchaineReprise(maintenant);

        return outboxRepository.save(event);
    }

    private String serialiserJson(Object objet) {
        try {
            return objectMapper.writeValueAsString(objet);
        } catch (JacksonException e) {
            throw new IllegalStateException("Impossible de sérialiser le payload outbox en JSON.", e);
        }
    }
}
