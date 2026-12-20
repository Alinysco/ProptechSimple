package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutOutbox;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.job.OutboxSyncWorker;
import ma.ensaj.proptech.repository.jpa.OutboxEventRepository;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Tests Outbox — Publication unifiée Oracle, projection MongoDB, reprises et relance manuelle. */
class OutboxServiceAndWorkerTest {

    private OutboxEventRepository outboxRepository;
    private RapportTechniqueService rapportTechniqueService;
    private EvenementActiviteService evenementActiviteService;
    private OutboxService outboxService;
    private OutboxSyncWorker worker;

    @BeforeEach
    void setUp() {
        outboxRepository = mock(OutboxEventRepository.class);
        rapportTechniqueService = mock(RapportTechniqueService.class);
        evenementActiviteService = mock(EvenementActiviteService.class);
        ObjectMapper objectMapper = JsonMapper.builder().build();

        outboxService = new OutboxService(outboxRepository, objectMapper);
        OutboxProcessorService processorService = new OutboxProcessorService(
            outboxRepository, rapportTechniqueService, evenementActiviteService, objectMapper
        );
        worker = new OutboxSyncWorker(processorService);

        when(outboxRepository.save(any(OutboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void publierEtSynchroniserUnEvenementContratVersMongo() {
        OutboxEvent event = outboxService.publier(
            "CONTRAT_ACTIVE",
            OutboxEvent.AGREGAT_CONTRAT,
            42L,
            Map.of("contratId", 42L, "statut", "ACTIF")
        );

        assertNotNull(event.getId());
        assertEquals(StatutOutbox.PENDING, event.getStatut());

        simulerReservation(event);
        boolean traite = worker.traiterProchain();

        assertTrue(traite);
        assertEquals(StatutOutbox.DONE, event.getStatut());
        verify(evenementActiviteService).projeterDepuisOutbox(
            eq(event.getId()), eq("CONTRAT_ACTIVE"), eq(OutboxEvent.AGREGAT_CONTRAT), eq(42L), any(), any()
        );
    }

    @Test
    void panneMongoPlanifieReprisePuisPasseEnFailedEtPermetRelanceManuelle() {
        OutboxEvent event = outboxService.publier(
            "PAIEMENT_CONFIRME",
            OutboxEvent.AGREGAT_PAIEMENT,
            99L,
            Map.of("paiementId", 99L, "montant", "4800.00")
        );

        simulerReservation(event);
        doThrow(new DataAccessResourceFailureException("MongoDB indisponible"))
            .when(evenementActiviteService).projeterDepuisOutbox(any(), any(), any(), any(), any(), any());

        // Tentative 1 -> reste PENDING avec tentatives = 1
        worker.traiterProchain();
        assertEquals(StatutOutbox.PENDING, event.getStatut());
        assertEquals(1, event.getTentatives());

        // 5e échec -> passe en FAILED
        event.setTentatives(4);
        worker.traiterProchain();
        assertEquals(StatutOutbox.FAILED, event.getStatut());
        assertEquals(5, event.getTentatives());

        // Relance manuelle -> revient en PENDING (tentatives = 0)
        when(outboxRepository.findTopByTypeAgregatAndAgregatIdOrderByCreeLeDesc(OutboxEvent.AGREGAT_PAIEMENT, 99L))
            .thenReturn(Optional.of(event));
        OutboxEvent relance = outboxService.relancer(OutboxEvent.AGREGAT_PAIEMENT, 99L);
        assertEquals(StatutOutbox.PENDING, relance.getStatut());
        assertEquals(0, relance.getTentatives());

        // Relance interdite sur un événement DONE
        event.setStatut(StatutOutbox.DONE);
        assertThrows(BusinessException.class, () -> outboxService.relancer(OutboxEvent.AGREGAT_PAIEMENT, 99L));
    }

    private void simulerReservation(OutboxEvent event) {
        when(outboxRepository.trouverCandidatsAReserverPourTypes(anyCollection(), any(), any()))
            .thenReturn(List.of(event));
        when(outboxRepository.reserverAvecBail(eq(event.getId()), any(), any(), any())).thenAnswer(inv -> {
            event.setStatut(StatutOutbox.PROCESSING);
            event.setJetonBail(inv.getArgument(1));
            event.setBailJusqua(inv.getArgument(2));
            return 1;
        });
        when(outboxRepository.findById(event.getId())).thenReturn(Optional.of(event));
    }
}
