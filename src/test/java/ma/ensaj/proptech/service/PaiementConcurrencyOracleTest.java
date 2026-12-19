package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.dto.response.PaymentCallbackResponse;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.exception.BusinessException;

/**
 * Tests Oracle réels (@Tag("external")) prouvant les règles C3 (solde sous concurrence)
 * et S3 (idempotence de deux callbacks simultanés).
 */
@Tag("external")
@SpringBootTest(properties = {
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.show-sql=false",
    "spring.task.scheduling.enabled=false",
    "proptech.annonces.veille-active=false"
})
class PaiementConcurrencyOracleTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private PaiementService paiementService;

    @AfterEach
    void nettoyerSecurite() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void deuxConfirmationsConcurrentesRespectentLeSoldeC3() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 18);
        String emailGest = "gest-c3-" + tag + "@example.invalid";
        String emailProp = "prop-c3-" + tag + "@example.invalid";
        String emailLoc = "loc-c3-" + tag + "@example.invalid";

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        FixtureC3 fixture = tx.execute(status -> insererFixture(tag, emailGest, emailProp, emailLoc, true));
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
                            paiementService.confirmerPaiement(fixture.paiementAId());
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
                        return assertThrows(BusinessException.class, () -> paiementService.confirmerPaiement(fixture.paiementBId()));
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                });

                attendre(tentative);
                assertThrows(TimeoutException.class, () -> concurrent.get(300, TimeUnit.MILLISECONDS));

                autoriserCommit.countDown();
                gagnant.get(10, TimeUnit.SECONDS);
                assertNotNull(concurrent.get(10, TimeUnit.SECONDS));

                assertEquals("CONFIRME", jdbc.queryForObject("SELECT statut FROM paiements WHERE id = ?", String.class, fixture.paiementAId()));
                assertEquals("DECLARE", jdbc.queryForObject("SELECT statut FROM paiements WHERE id = ?", String.class, fixture.paiementBId()));
            } finally {
                autoriserCommit.countDown();
            }
        } finally {
            nettoyerFixture(tx, fixture, emailGest, emailProp, emailLoc);
        }
    }

    @Test
    void deuxCallbacksConcurrentsAvecMemeReferenceSontIdempotentsS3() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 18);
        String emailGest = "gest-s3-" + tag + "@example.invalid";
        String emailProp = "prop-s3-" + tag + "@example.invalid";
        String emailLoc = "loc-s3-" + tag + "@example.invalid";
        String refExterne = "EXT-S3-" + tag;

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        FixtureC3 fixture = tx.execute(status -> insererFixture(tag, emailGest, emailProp, emailLoc, false));
        assertNotNull(fixture);

        PaymentCallbackRequest callback = new PaymentCallbackRequest(
            refExterne, fixture.echeanceId(), new BigDecimal("4800.00"), StatutPaiement.CONFIRME, "Test S3"
        );

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            CountDownLatch verrouAcquis = new CountDownLatch(1);
            CountDownLatch tentative = new CountDownLatch(1);
            CountDownLatch autoriserCommit = new CountDownLatch(1);

            try {
                Future<PaymentCallbackResponse> premier = pool.submit(() -> tx.execute(status -> {
                    PaymentCallbackResponse res = paiementService.traiterCallback(callback);
                    verrouAcquis.countDown();
                    attendre(autoriserCommit);
                    return res;
                }));

                attendre(verrouAcquis);

                Future<PaymentCallbackResponse> doublon = pool.submit(() -> {
                    tentative.countDown();
                    return paiementService.traiterCallback(callback);
                });

                attendre(tentative);
                assertThrows(TimeoutException.class, () -> doublon.get(300, TimeUnit.MILLISECONDS));

                autoriserCommit.countDown();
                assertFalse(premier.get(10, TimeUnit.SECONDS).dejaTraite());
                assertTrue(doublon.get(10, TimeUnit.SECONDS).dejaTraite());
                assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM paiements WHERE reference_externe = ?", Integer.class, refExterne));
            } finally {
                autoriserCommit.countDown();
            }
        } finally {
            nettoyerFixture(tx, fixture, emailGest, emailProp, emailLoc);
        }
    }

    private FixtureC3 insererFixture(String tag, String emailGest, String emailProp, String emailLoc, boolean avecPaiements) {
        long gestId = insererUtilisateur(emailGest, "GESTIONNAIRE");
        long propId = insererUtilisateur(emailProp, "PROPRIETAIRE");
        long locId = insererUtilisateur(emailLoc, "LOCATAIRE");

        String refBien = "BIEN-C3-" + tag;
        jdbc.update("INSERT INTO biens(reference, proprietaire_id, adresse, ville, type, surface, actif) VALUES (?, ?, 'Rue C3', 'El Jadida', 'APPARTEMENT', 80, 1)", refBien, propId);
        long bienId = jdbc.queryForObject("SELECT id FROM biens WHERE reference = ?", Long.class, refBien);

        Timestamp now = Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC));
        String refContrat = "CTR-C3-" + tag;
        jdbc.update("INSERT INTO contrats(reference, bien_id, locataire_id, gestionnaire_id, statut, cree_le) VALUES (?, ?, ?, ?, 'ACTIF', ?)", refContrat, bienId, locId, gestId, now);
        long contratId = jdbc.queryForObject("SELECT id FROM contrats WHERE reference = ?", Long.class, refContrat);

        jdbc.update(
            "INSERT INTO versions_contrat(contrat_id, numero, date_debut, date_fin, loyer, charges, jour_echeance, statut, date_effet, auteur_id, motif, cree_le) VALUES (?, 1, ?, ?, 4300.00, 500.00, 5, 'VALIDEE', ?, ?, 'Test C3', ?)",
            contratId, Date.valueOf(LocalDate.of(2031, 5, 1)), Date.valueOf(LocalDate.of(2032, 4, 30)), Date.valueOf(LocalDate.of(2031, 5, 1)), gestId, now
        );

        jdbc.update("INSERT INTO echeances(contrat_id, periode, montant, date_limite) VALUES (?, '2031-05', 4800.00, ?)", contratId, Date.valueOf(LocalDate.of(2031, 5, 5)));
        long echeanceId = jdbc.queryForObject("SELECT id FROM echeances WHERE contrat_id = ? AND periode = '2031-05'", Long.class, contratId);

        Long pA = null;
        Long pB = null;
        if (avecPaiements) {
            jdbc.update("INSERT INTO paiements(echeance_id, montant, statut, reference_externe, mode_paiement, motif, date_versement) VALUES (?, 3000.00, 'DECLARE', ?, 'VIREMENT', 'A', ?)", echeanceId, "PA-" + tag, now);
            jdbc.update("INSERT INTO paiements(echeance_id, montant, statut, reference_externe, mode_paiement, motif, date_versement) VALUES (?, 3000.00, 'DECLARE', ?, 'VIREMENT', 'B', ?)", echeanceId, "PB-" + tag, now);
            pA = jdbc.queryForObject("SELECT id FROM paiements WHERE reference_externe = ?", Long.class, "PA-" + tag);
            pB = jdbc.queryForObject("SELECT id FROM paiements WHERE reference_externe = ?", Long.class, "PB-" + tag);
        }
        return new FixtureC3(bienId, contratId, echeanceId, pA, pB);
    }

    private long insererUtilisateur(String email, String role) {
        jdbc.update("INSERT INTO utilisateurs(email, actif, role_id) VALUES (?, 1, (SELECT id FROM roles WHERE nom = ?))", email, role);
        return jdbc.queryForObject("SELECT id FROM utilisateurs WHERE email = ?", Long.class, email);
    }

    private void nettoyerFixture(TransactionTemplate tx, FixtureC3 f, String emailGest, String emailProp, String emailLoc) {
        tx.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM outbox_events WHERE type_agregat = 'PAIEMENT' AND agregat_id IN (SELECT id FROM paiements WHERE echeance_id = ?)", f.echeanceId());
            jdbc.update("DELETE FROM paiements WHERE echeance_id = ?", f.echeanceId());
            jdbc.update("DELETE FROM journaux_audit WHERE contrat_id = ?", f.contratId());
            jdbc.update("DELETE FROM echeances WHERE id = ?", f.echeanceId());
            jdbc.update("DELETE FROM versions_contrat WHERE contrat_id = ?", f.contratId());
            jdbc.update("DELETE FROM contrats WHERE id = ?", f.contratId());
            jdbc.update("DELETE FROM biens WHERE id = ?", f.bienId());
            jdbc.update("DELETE FROM utilisateurs WHERE email IN (?, ?, ?)", emailGest, emailProp, emailLoc);
        });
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

    private record FixtureC3(long bienId, long contratId, long echeanceId, Long paiementAId, Long paiementBId) {}
}
