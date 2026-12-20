package ma.ensaj.proptech.job;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.service.OutboxProcessorService;

/**
 * Worker planifié qui projette les événements Oracle ({@code outbox_events}) vers MongoDB.
 * Délègue chaque événement à {@link OutboxProcessorService} afin que chaque traitement
 * s'exécute dans sa propre transaction Spring (évite le piège de l'auto-invocation).
 */
@Component
@RequiredArgsConstructor
public class OutboxSyncWorker {

    private final OutboxProcessorService outboxProcessorService;

    @Value("${app.outbox.batch-size:10}")
    private int batchSize = 10;

    @Scheduled(fixedDelayString = "${app.outbox.poll-delay-ms:5000}")
    public void executerCycle() {
        int traites = 0;
        while (traites < batchSize && outboxProcessorService.traiterProchain()) {
            traites++;
        }
    }

    public boolean traiterProchain() {
        return outboxProcessorService.traiterProchain();
    }
}
