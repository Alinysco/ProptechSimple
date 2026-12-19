package ma.ensaj.proptech.integration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.UnauthorizedException;
import ma.ensaj.proptech.integration.SimulatedPaymentGatewayClient.PaymentInitiationRequest;
import ma.ensaj.proptech.integration.SimulatedPaymentGatewayClient.SignedPaymentNotification;

/** Tests S3 — Signature HMAC-SHA256 et scénarios du simulateur de paiement. */
class PaymentSimulatorAndSignatureTest {

    private final PaymentCallbackSignatureService signatureService =
        new PaymentCallbackSignatureService("secret-test-proptech");
    private final SimulatedPaymentGatewayClient simulator =
        new SimulatedPaymentGatewayClient(signatureService);

    @Test
    void signatureHmacAccepteRequeteValideEtRejetteFalsification() {
        PaymentCallbackRequest req = new PaymentCallbackRequest(
            "SIM-001", 12L, new BigDecimal("3800.00"), StatutPaiement.CONFIRME, "OK"
        );
        String sig = signatureService.signer(req);

        assertDoesNotThrow(() -> signatureService.verifierSignature(req, sig));
        assertThrows(UnauthorizedException.class, () -> signatureService.verifierSignature(req, ""));
        assertThrows(UnauthorizedException.class, () -> signatureService.verifierSignature(req, "bad-signature"));

        PaymentCallbackRequest modifie = new PaymentCallbackRequest(
            "SIM-001", 12L, new BigDecimal("3900.00"), StatutPaiement.CONFIRME, "OK"
        );
        assertThrows(UnauthorizedException.class, () -> signatureService.verifierSignature(modifie, sig));
    }

    @Test
    void simulateurCouvreLesCinqScenarios() {
        List<SignedPaymentNotification> confirme = simulator.simulerPaiement(
            new PaymentInitiationRequest("SIM-1", 10L, new BigDecimal("3800"), PaymentSimulationScenario.CONFIRME)
        );
        assertEquals(1, confirme.size());
        assertEquals(StatutPaiement.CONFIRME, confirme.get(0).payload().statut());

        List<SignedPaymentNotification> refuse = simulator.simulerPaiement(
            new PaymentInitiationRequest("SIM-2", 10L, new BigDecimal("3800"), PaymentSimulationScenario.REFUSE)
        );
        assertEquals(StatutPaiement.REFUSE, refuse.get(0).payload().statut());

        List<SignedPaymentNotification> doublon = simulator.simulerPaiement(
            new PaymentInitiationRequest("SIM-3", 10L, new BigDecimal("3800"), PaymentSimulationScenario.DOUBLON)
        );
        assertEquals(2, doublon.size());

        List<SignedPaymentNotification> montantIncorrect = simulator.simulerPaiement(
            new PaymentInitiationRequest("SIM-4", 10L, new BigDecimal("3800"), PaymentSimulationScenario.MONTANT_INCORRECT)
        );
        assertEquals(new BigDecimal("3801.00"), montantIncorrect.get(0).payload().montant());

        assertThrows(BusinessException.class, () -> simulator.simulerPaiement(
            new PaymentInitiationRequest("SIM-5", 10L, new BigDecimal("3800"), PaymentSimulationScenario.ERREUR_PRESTATAIRE)
        ));
    }
}
