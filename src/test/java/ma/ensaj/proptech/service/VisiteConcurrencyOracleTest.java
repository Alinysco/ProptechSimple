package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ma.ensaj.proptech.entity.StatutVisite;
import ma.ensaj.proptech.exception.BusinessException;

/**
 * Test Oracle réel (@Tag("external")) prouvant la règle de concurrence C2 :
 * deux confirmations concurrentes de visites qui se chevauchent sont sérialisées
 * par verrouillage pessimiste dans l'ordre constant Bien -> Agent.
 */
@Tag("external")
@SpringBootTest(properties = {
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.show-sql=false",
    "spring.task.scheduling.enabled=false"
})
class VisiteConcurrencyOracleTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private VisiteService visiteService;

    @AfterEach
    void nettoyerSecurite() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void deuxConfirmationsVisitesConcurrentesSerialisentParVerrouC2() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 14);
        String emailProp = "prop-c2-" + tag + "@example.invalid";
        String emailAgent = "agent-c2-" + tag + "@example.invalid";
        String emailCand1 = "cand1-c2-" + tag + "@example.invalid";
        String emailCand2 = "cand2-c2-" + tag + "@example.invalid";

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        FixtureC2 fixture = tx.execute(status -> insererFixture(tag, emailProp, emailAgent, emailCand1, emailCand2));
        assertNotNull(fixture);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            CountDownLatch verrouAcquis = new CountDownLatch(1);
            CountDownLatch tentative = new CountDownLatch(1);
            CountDownLatch autoriserCommit = new CountDownLatch(1);

            try {
                Future<?> gagnant = pool.submit(() -> {
                    authentifier(emailAgent);
                    try {
                        tx.executeWithoutResult(status -> {
                            visiteService.traiter(fixture.visiteAId(), StatutVisite.CONFIRMEE, null);
                            verrouAcquis.countDown();
                            attendre(autoriserCommit);
                        });
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                });

                attendre(verrouAcquis);

                Future<BusinessException> concurrent = pool.submit(() -> {
                    authentifier(emailAgent);
                    try {
                        tentative.countDown();
                        return assertThrows(
                            BusinessException.class,
                            () -> visiteService.traiter(fixture.visiteBId(), StatutVisite.CONFIRMEE, null)
                        );
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                });

                attendre(tentative);
                assertThrows(TimeoutException.class, () -> concurrent.get(300, TimeUnit.MILLISECONDS));

                autoriserCommit.countDown();
                gagnant.get(10, TimeUnit.SECONDS);
                assertNotNull(concurrent.get(10, TimeUnit.SECONDS));

                assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM visites WHERE annonce_id = ? AND statut = 'CONFIRMEE'",
                    Integer.class, fixture.annonceId()
                ));
                assertEquals("CONFIRMEE", jdbc.queryForObject("SELECT statut FROM visites WHERE id = ?", String.class, fixture.visiteAId()));
                assertEquals("DEMANDEE", jdbc.queryForObject("SELECT statut FROM visites WHERE id = ?", String.class, fixture.visiteBId()));
            } finally {
                autoriserCommit.countDown();
            }
        } finally {
            tx.executeWithoutResult(status -> {
                jdbc.update("DELETE FROM outbox_events WHERE type_agregat = 'VISITE' AND agregat_id IN (?, ?)", fixture.visiteAId(), fixture.visiteBId());
                jdbc.update("DELETE FROM visites WHERE id IN (?, ?)", fixture.visiteAId(), fixture.visiteBId());
                jdbc.update("DELETE FROM creneaux_agents WHERE agent_id = ?", fixture.agentId());
                jdbc.update("DELETE FROM annonces WHERE id = ?", fixture.annonceId());
                jdbc.update("DELETE FROM affectations_agents_biens WHERE bien_id = ?", fixture.bienId());
                jdbc.update("DELETE FROM biens WHERE id = ?", fixture.bienId());
                jdbc.update("DELETE FROM utilisateurs WHERE email IN (?, ?, ?, ?)", emailProp, emailAgent, emailCand1, emailCand2);
            });
        }
    }

    private FixtureC2 insererFixture(String tag, String emailProp, String emailAgent, String emailCand1, String emailCand2) {
        long propId = insererUtilisateur(emailProp, "PROPRIETAIRE");
        long agentId = insererUtilisateur(emailAgent, "AGENT");
        long cand1Id = insererUtilisateur(emailCand1, "CANDIDAT");
        long cand2Id = insererUtilisateur(emailCand2, "CANDIDAT");

        String refBien = "BIEN-C2-" + tag;
        jdbc.update("INSERT INTO biens(reference, proprietaire_id, adresse, ville, type, surface, actif) VALUES (?, ?, 'Rue C2', 'El Jadida', 'APPARTEMENT', 70, 1)", refBien, propId);
        long bienId = jdbc.queryForObject("SELECT id FROM biens WHERE reference = ?", Long.class, refBien);

        jdbc.update("INSERT INTO affectations_agents_biens(bien_id, agent_id, actif) VALUES (?, ?, 1)", bienId, agentId);

        LocalDate dateDispo = LocalDate.now().plusDays(10);
        jdbc.update("INSERT INTO annonces(titre, conditions, loyer, charges, date_disponibilite, statut, bien_id, agent_id) VALUES (?, 'Conditions C2', 3500.00, 200.00, ?, 'PUBLIEE', ?, ?)",
            "Annonce C2 " + tag, Date.valueOf(dateDispo), bienId, agentId);
        long annonceId = jdbc.queryForObject("SELECT id FROM annonces WHERE bien_id = ?", Long.class, bienId);

        LocalDateTime debutCreneau = LocalDateTime.now().plusDays(5).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime finCreneau = debutCreneau.plusHours(4);
        jdbc.update("INSERT INTO creneaux_agents(agent_id, debut, fin) VALUES (?, ?, ?)",
            agentId, Timestamp.valueOf(debutCreneau), Timestamp.valueOf(finCreneau));

        LocalDateTime vADebut = debutCreneau.plusMinutes(30);
        LocalDateTime vAFin = vADebut.plusHours(1);
        LocalDateTime vBDebut = debutCreneau.plusHours(1);
        LocalDateTime vBFin = vBDebut.plusHours(1);

        jdbc.update("INSERT INTO visites(annonce_id, agent_id, candidat_id, debut, fin, statut) VALUES (?, ?, ?, ?, ?, 'DEMANDEE')",
            annonceId, agentId, cand1Id, Timestamp.valueOf(vADebut), Timestamp.valueOf(vAFin));
        jdbc.update("INSERT INTO visites(annonce_id, agent_id, candidat_id, debut, fin, statut) VALUES (?, ?, ?, ?, ?, 'DEMANDEE')",
            annonceId, agentId, cand2Id, Timestamp.valueOf(vBDebut), Timestamp.valueOf(vBFin));

        long vAId = jdbc.queryForObject("SELECT id FROM visites WHERE annonce_id = ? AND candidat_id = ?", Long.class, annonceId, cand1Id);
        long vBId = jdbc.queryForObject("SELECT id FROM visites WHERE annonce_id = ? AND candidat_id = ?", Long.class, annonceId, cand2Id);
        return new FixtureC2(bienId, agentId, annonceId, vAId, vBId);
    }

    private long insererUtilisateur(String email, String role) {
        jdbc.update("INSERT INTO utilisateurs(email, actif, role_id) VALUES (?, 1, (SELECT id FROM roles WHERE nom = ?))", email, role);
        return jdbc.queryForObject("SELECT id FROM utilisateurs WHERE email = ?", Long.class, email);
    }

    private static void authentifier(String email) {
        SecurityContextHolder.getContext().setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(email, null, List.of())
        );
    }

    private static void attendre(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private record FixtureC2(long bienId, long agentId, long annonceId, long visiteAId, long visiteBId) {}
}
