package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ma.ensaj.proptech.document.EvenementActivite;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutOutbox;
import ma.ensaj.proptech.job.OutboxSyncWorker;
import ma.ensaj.proptech.repository.jpa.OutboxEventRepository;
import ma.ensaj.proptech.repository.mongo.EvenementActiviteRepository;

/**
 * Test d'intégration réel Oracle -> MongoDB (@Tag("external")) prouvant que le proxy
 * Spring {@code @Transactional} fonctionne sans auto-invocation entre
 * {@link OutboxSyncWorker} et {@link OutboxProcessorService}.
 */
@Tag("external")
@SpringBootTest(properties = {
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.show-sql=false",
    "spring.task.scheduling.enabled=false"
})
class OutboxOracleMongoIntegrationTest {

    @Autowired
    private OutboxService outboxService;

    @Autowired
    private OutboxSyncWorker outboxSyncWorker;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private EvenementActiviteRepository evenementActiviteRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void cycleOutboxSynchroniseReellementOracleVersMongoSansAutoInvocation() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        long fakeAgregatId = 999_999L;

        OutboxEvent event = tx.execute(status -> outboxService.publier(
            "TEST_AUDIT_SYNC",
            OutboxEvent.AGREGAT_CONTRAT,
            fakeAgregatId,
            Map.of("origine", "integration-test")
        ));
        assertNotNull(event);
        String eventId = event.getId();

        try {
            // Exécute le vrai worker (et donc le proxy @Transactional d'OutboxProcessorService)
            outboxSyncWorker.executerCycle();

            OutboxEvent apres = outboxEventRepository.findById(eventId).orElseThrow();
            assertEquals(StatutOutbox.DONE, apres.getStatut());
            assertEquals(0, apres.getTentatives());

            EvenementActivite doc = evenementActiviteRepository.findByEventId(eventId).orElse(null);
            assertNotNull(doc);
            assertEquals("TEST_AUDIT_SYNC", doc.getType());
            assertEquals(OutboxEvent.AGREGAT_CONTRAT, doc.getTypeAgregat());
            assertEquals(fakeAgregatId, doc.getAggregateId());

            // Un second cycle ne doit créer aucun doublon
            outboxSyncWorker.executerCycle();
            assertTrue(evenementActiviteRepository.findByEventId(eventId).isPresent());
        } finally {
            evenementActiviteRepository.deleteById(eventId);
            outboxEventRepository.deleteById(eventId);
        }
    }
}
