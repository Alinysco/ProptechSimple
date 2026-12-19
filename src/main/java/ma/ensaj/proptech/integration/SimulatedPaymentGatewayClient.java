package ma.ensaj.proptech.integration;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.exception.BusinessException;

/**
 * Simulateur de prestataire de paiement (scénario S3).
 * Génère des notifications signées HMAC-SHA256 pour tester les cas :
 * confirmé, refusé, doublon, montant incorrect et erreur prestataire.
 */
@Component
@RequiredArgsConstructor
public class SimulatedPaymentGatewayClient {

    public record PaymentInitiationRequest(
        String referenceExterne,
        Long echeanceId,
        BigDecimal montant,
        PaymentSimulationScenario scenario
    ) {}

    public record SignedPaymentNotification(
        PaymentCallbackRequest payload,
        String signature
    ) {}

    private static final BigDecimal ECART_MONTANT_INCORRECT = new BigDecimal("1.00");

    private final PaymentCallbackSignatureService signatureService;

    public List<SignedPaymentNotification> simulerPaiement(PaymentInitiationRequest request) {
        validerRequete(request);

        BigDecimal montantNormalise = request.montant().setScale(2, RoundingMode.HALF_UP);
        PaymentSimulationScenario scenario = request.scenario();

        if (scenario == PaymentSimulationScenario.CONFIRME) {
            return List.of(creerNotificationSignee(
                request.referenceExterne(), request.echeanceId(), montantNormalise,
                StatutPaiement.CONFIRME, "Paiement confirmé par le simulateur."
            ));
        }
        if (scenario == PaymentSimulationScenario.REFUSE) {
            return List.of(creerNotificationSignee(
                request.referenceExterne(), request.echeanceId(), montantNormalise,
                StatutPaiement.REFUSE, "Paiement refusé par le simulateur (fonds insuffisants)."
            ));
        }
        if (scenario == PaymentSimulationScenario.DOUBLON) {
            SignedPaymentNotification notification = creerNotificationSignee(
                request.referenceExterne(), request.echeanceId(), montantNormalise,
                StatutPaiement.CONFIRME, "Paiement confirmé (notification répétée simulée)."
            );
            return List.of(notification, notification);
        }
        if (scenario == PaymentSimulationScenario.MONTANT_INCORRECT) {
            return List.of(creerNotificationSignee(
                request.referenceExterne(), request.echeanceId(), montantNormalise.add(ECART_MONTANT_INCORRECT),
                StatutPaiement.CONFIRME, "Notification avec montant incohérent simulée."
            ));
        }
        throw BusinessException.badGateway(
            "Erreur simulée du prestataire de paiement pour la référence " + request.referenceExterne()
        );
    }

    private void validerRequete(PaymentInitiationRequest request) {
        if (request == null || request.referenceExterne() == null || request.referenceExterne().isBlank()
                || request.echeanceId() == null || request.montant() == null
                || request.montant().compareTo(BigDecimal.ZERO) <= 0 || request.scenario() == null) {
            throw new IllegalArgumentException("Les paramètres de la simulation de paiement sont invalides.");
        }
    }

    private SignedPaymentNotification creerNotificationSignee(
            String referenceExterne, Long echeanceId, BigDecimal montant, StatutPaiement statut, String motif) {
        PaymentCallbackRequest payload = new PaymentCallbackRequest(referenceExterne, echeanceId, montant, statut, motif);
        return new SignedPaymentNotification(payload, signatureService.signer(payload));
    }
}
