package ma.ensaj.proptech.exception;

import org.springframework.http.HttpStatus;

/**
 * Exception dédiée aux erreurs OTP (code invalide, expiré, déjà utilisé, trop de tentatives).
 * Conservée séparée afin de pouvoir utiliser {@code @Transactional(noRollbackFor = OtpException.class)}
 * dans {@code ContratService.activer(...)}.
 */
public class OtpException extends BusinessException {

    public OtpException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
