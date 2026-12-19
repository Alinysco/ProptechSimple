package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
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

import ma.ensaj.proptech.exception.BusinessException;

/**
 * Test Oracle réel (@Tag("external")) prouvant la règle de concurrence C1 :
 * deux signatures concurrentes sur le même Bien sont sérialisées par SELECT ... FOR UPDATE.
 */
@Tag("external")
@SpringBootTest(properties = {
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.show-sql=false",
    "spring.task.scheduling.enabled=false",
    "proptech.annonces.veille-active=false"
})
class ContratConcurrencyOracleTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private ContratService contratService;

    @AfterEach
    void nettoyerSecurite() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void deuxSignaturesConcurrentesSurLeMemeBienSerialisentParVerrouOracleC1() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 18);
        String emailGest = "gest-c1-" + tag + "@example.invalid";
        String emailProp = "prop-c1-" + tag + "@example.invalid";
        String emailLoc = "loc-c1-" + tag + "@example.invalid";

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        FixtureC1 fixture = tx.execute(status -> insererFixture(tag, emailGest, emailProp, emailLoc));
        assertNotNull(fixture);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            CountDownLatch verrouAcquis = new CountDownLatch(1);
            CountDownLatch tentative = new CountDownLatch(1);
            CountDownLatch autoriserCommit = new CountDownLatch(1);

            try {
                Future<?> gagnant = pool.submit(() -> {
                    authentifier(emailGest);
                    try {
                        tx.executeWithoutResult(status -> {
                            contratService.signer(fixture.contratAId());
                            verrouAcquis.countDown();
                            attendre(autoriserCommit);
                        });
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                });

                attendre(verrouAcquis);

                Future<BusinessException> concurrent = pool.submit(() -> {
                    authentifier(emailGest);
                    try {
                        tentative.countDown();
                        return assertThrows(BusinessException.class, () -> contratService.signer(fixture.contratBId()));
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
                    "SELECT COUNT(*) FROM contrats WHERE bien_id = ? AND statut = 'SIGNE'", Integer.class, fixture.bienId()
                ));
                assertEquals("SIGNE", jdbc.queryForObject("SELECT statut FROM contrats WHERE id = ?", String.class, fixture.contratAId()));
                assertEquals("VALIDE", jdbc.queryForObject("SELECT statut FROM contrats WHERE id = ?", String.class, fixture.contratBId()));
            } finally {
                autoriserCommit.countDown();
            }
        } finally {
            tx.executeWithoutResult(status -> {
                jdbc.update("DELETE FROM outbox_events WHERE type_agregat = 'CONTRAT' AND agregat_id IN (?, ?)", fixture.contratAId(), fixture.contratBId());
                jdbc.update("DELETE FROM journaux_audit WHERE contrat_id IN (?, ?)", fixture.contratAId(), fixture.contratBId());
                jdbc.update("DELETE FROM versions_contrat WHERE contrat_id IN (?, ?)", fixture.contratAId(), fixture.contratBId());
                jdbc.update("DELETE FROM contrats WHERE id IN (?, ?)", fixture.contratAId(), fixture.contratBId());
                jdbc.update("DELETE FROM biens WHERE id = ?", fixture.bienId());
                jdbc.update("DELETE FROM utilisateurs WHERE email IN (?, ?, ?)", emailGest, emailProp, emailLoc);
            });
        }
    }

    private FixtureC1 insererFixture(String tag, String emailGest, String emailProp, String emailLoc) {
        long gestId = insererUtilisateur(emailGest, "GESTIONNAIRE");
        long propId = insererUtilisateur(emailProp, "PROPRIETAIRE");
        long locId = insererUtilisateur(emailLoc, "LOCATAIRE");

        String refBien = "BIEN-C1-" + tag;
        jdbc.update("INSERT INTO biens(reference, proprietaire_id, adresse, ville, type, surface, actif) VALUES (?, ?, 'Rue C1', 'El Jadida', 'APPARTEMENT', 75, 1)", refBien, propId);
        long bienId = jdbc.queryForObject("SELECT id FROM biens WHERE reference = ?", Long.class, refBien);

        Timestamp now = Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC));
        long cA = insererContrat("CTR-A-" + tag, bienId, locId, gestId, LocalDate.of(2031, 1, 1), LocalDate.of(2031, 12, 31), now);
        long cB = insererContrat("CTR-B-" + tag, bienId, locId, gestId, LocalDate.of(2031, 6, 1), LocalDate.of(2032, 5, 31), now);
        return new FixtureC1(bienId, cA, cB);
    }

    private long insererUtilisateur(String email, String role) {
        jdbc.update("INSERT INTO utilisateurs(email, actif, role_id) VALUES (?, 1, (SELECT id FROM roles WHERE nom = ?))", email, role);
        return jdbc.queryForObject("SELECT id FROM utilisateurs WHERE email = ?", Long.class, email);
    }

    private long insererContrat(String ref, long bienId, long locId, long gestId, LocalDate debut, LocalDate fin, Timestamp now) {
        jdbc.update("INSERT INTO contrats(reference, bien_id, locataire_id, gestionnaire_id, statut, cree_le) VALUES (?, ?, ?, ?, 'VALIDE', ?)", ref, bienId, locId, gestId, now);
        long id = jdbc.queryForObject("SELECT id FROM contrats WHERE reference = ?", Long.class, ref);
        jdbc.update(
            "INSERT INTO versions_contrat(contrat_id, numero, date_debut, date_fin, loyer, charges, jour_echeance, statut, date_effet, auteur_id, motif, cree_le) VALUES (?, 1, ?, ?, ?, ?, 5, 'VALIDEE', ?, ?, 'Test C1', ?)",
            id, Date.valueOf(debut), Date.valueOf(fin), new BigDecimal("4000.00"), new BigDecimal("500.00"), Date.valueOf(debut), gestId, now
        );
        return id;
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

    private record FixtureC1(long bienId, long contratAId, long contratBId) {}
}
