package ma.ensaj.proptech.integration;

import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.exception.UnauthorizedException;

@Component
public class PaymentCallbackSignatureService {

    public static final String SIGNATURE_HEADER = "X-Payment-Signature";
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final byte[] secretBytes;

    public PaymentCallbackSignatureService(
            @Value("${app.payment.callback-secret}") String secret) {
        if (secret == null || secret.isBlank() || secret.trim().length() < 16) {
            throw new IllegalArgumentException("Le secret de signature paiement doit contenir au moins 16 caractères.");
        }
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String signer(PaymentCallbackRequest request) {
        String payload = construirePayloadCanonique(request);
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALGORITHM));
            byte[] signatureBytes = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : signatureBytes) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Impossible de calculer la signature HMAC-SHA256.", e);
        }
    }

    public void verifierSignature(PaymentCallbackRequest request, String signatureRecue) {
        if (signatureRecue == null || signatureRecue.isBlank()) {
            throw new UnauthorizedException("En-tête de signature manquant.");
        }
        String signatureAttendue = signer(request);
        byte[] attendueBytes = signatureAttendue.getBytes(StandardCharsets.UTF_8);
        byte[] recueBytes = signatureRecue.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);

        if (!MessageDigest.isEqual(attendueBytes, recueBytes)) {
            throw new UnauthorizedException("Signature du callback paiement invalide.");
        }
    }

    private String construirePayloadCanonique(PaymentCallbackRequest request) {
        if (request == null
                || request.referenceExterne() == null
                || request.echeanceId() == null
                || request.montant() == null
                || request.statut() == null) {
            throw new IllegalArgumentException("Les champs obligatoires du callback sont requis pour la signature.");
        }
        String montantNormalise = request.montant()
                .setScale(2, RoundingMode.HALF_UP)
                .toPlainString();
        return request.referenceExterne()
                + "|" + request.echeanceId()
                + "|" + montantNormalise
                + "|" + request.statut().name();
    }
}