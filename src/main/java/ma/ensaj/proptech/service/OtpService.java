package ma.ensaj.proptech.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.OtpResponse;
import ma.ensaj.proptech.entity.ChallengeOtp;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.OtpException;
import ma.ensaj.proptech.repository.jpa.ChallengeOtpRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;

/** Service OTP pour l'activation sécurisée d'un contrat (code à 6 chiffres, haché en HMAC-SHA256). */
@Service
@RequiredArgsConstructor
public class OtpService {

    private static final String ACTION = "ACTIVATION_CONTRAT";

    private final ChallengeOtpRepository otpRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final EmailService emailService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${app.otp.max-attempts}")
    private int maxAttempts;

    @Value("${app.otp.expiration}")
    private long expirationSeconds;

    @Value("${app.otp.resend-delay}")
    private long resendDelay;

    @Value("${app.otp.secret}")
    private String secret;

    @Transactional
    public OtpResponse generateOtp(Long utilisateurId, Long versionContratId) {
        if (versionContratId == null || versionContratId <= 0) {
            throw new OtpException("Version du contrat invalide.");
        }

        Utilisateur utilisateur = utilisateurRepository.findByIdForUpdate(utilisateurId)
            .orElseThrow(() -> new OtpException("Utilisateur introuvable."));

        if (!utilisateur.isActif() || !"GESTIONNAIRE".equals(utilisateur.getRole().getNom())) {
            throw new OtpException("Opération non autorisée.");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        Optional<ChallengeOtp> lastChallenge = otpRepository
            .findFirstByUtilisateur_IdAndActionAndVersionContratIdOrderByIdDesc(utilisateurId, ACTION, versionContratId);
        if (lastChallenge.isPresent() && now.isBefore(lastChallenge.get().getCreeLe().plusSeconds(resendDelay))) {
            throw new OtpException("Veuillez attendre avant de demander un nouveau code.");
        }

        // Invalider les anciens codes non utilisés pour cette version de contrat.
        List<ChallengeOtp> anciens = otpRepository
            .findByUtilisateur_IdAndActionAndVersionContratIdAndUtiliseFalse(utilisateurId, ACTION, versionContratId);
        for (ChallengeOtp ancien : anciens) {
            ancien.setUtilise(true);
        }
        otpRepository.saveAll(anciens);

        String code = String.format(Locale.ROOT, "%06d", secureRandom.nextInt(1_000_000));

        ChallengeOtp challenge = new ChallengeOtp();
        challenge.setUtilisateur(utilisateur);
        challenge.setAction(ACTION);
        challenge.setVersionContratId(versionContratId);
        challenge.setCreeLe(now);
        challenge.setExpiration(now.plusSeconds(expirationSeconds));
        challenge.setTentatives(0);
        challenge.setUtilise(false);
        challenge.setHash("PENDING");
        challenge = otpRepository.saveAndFlush(challenge);

        // Maintenant que l'ID est généré, calculer et sauvegarder le hash HMAC-SHA256.
        challenge.setHash(calculerHash(challenge.getId(), code));
        otpRepository.save(challenge);

        emailService.sendOtp(utilisateur.getEmail(), code);
        return new OtpResponse(challenge.getId(), challenge.getExpiration(), resendDelay);
    }

    @Transactional(noRollbackFor = OtpException.class)
    public void verifyAndConsume(Long utilisateurId, Long versionContratId, Long challengeId, String code) {
        Utilisateur utilisateur = utilisateurRepository.findByIdForUpdate(utilisateurId).orElse(null);
        if (utilisateur == null || !utilisateur.isActif() || !"GESTIONNAIRE".equals(utilisateur.getRole().getNom())) {
            throw new OtpException("Challenge OTP invalide pour ce contrat ou cet utilisateur.");
        }

        ChallengeOtp challenge = otpRepository.findByIdForUpdate(challengeId).orElse(null);
        if (challenge == null
                || !challenge.getUtilisateur().getId().equals(utilisateurId)
                || !ACTION.equals(challenge.getAction())
                || !Objects.equals(challenge.getVersionContratId(), versionContratId)) {
            throw new OtpException("Challenge OTP invalide pour ce contrat ou cet utilisateur.");
        }

        if (challenge.isUtilise()) {
            throw new OtpException("Ce code OTP a déjà été utilisé.");
        }
        if (!challenge.getExpiration().isAfter(LocalDateTime.now(ZoneOffset.UTC))) {
            throw new OtpException("Le code OTP a expiré. Veuillez demander un nouveau code.");
        }
        if (challenge.getTentatives() >= maxAttempts) {
            throw new OtpException("Nombre maximal de tentatives OTP atteint.");
        }

        boolean valide = code != null
            && code.matches("[0-9]{6}")
            && verifierHash(challenge.getId(), code, challenge.getHash());

        if (!valide) {
            challenge.setTentatives(challenge.getTentatives() + 1);
            otpRepository.save(challenge);
            if (challenge.getTentatives() >= maxAttempts) {
                throw new OtpException("Nombre maximal de tentatives OTP atteint.");
            }
            throw new OtpException("Code OTP invalide.");
        }

        challenge.setUtilise(true);
        otpRepository.save(challenge);
    }

    public String calculerHash(Long challengeId, String code) {
        try {
            byte[] key = Base64.getDecoder().decode(secret);
            if (key.length < 32) {
                throw new IllegalStateException("Secret OTP trop court (32 octets minimum).");
            }
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] result = mac.doFinal((challengeId + ":" + code).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(result);
        } catch (Exception e) {
            throw new IllegalStateException("Erreur lors du hachage OTP.", e);
        }
    }

    public boolean verifierHash(Long challengeId, String code, String storedHash) {
        if (storedHash == null) {
            return false;
        }
        byte[] attendu = calculerHash(challengeId, code).getBytes(StandardCharsets.UTF_8);
        byte[] stocke = storedHash.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(attendu, stocke);
    }
}
