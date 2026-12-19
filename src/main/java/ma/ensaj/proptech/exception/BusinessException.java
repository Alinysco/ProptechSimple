package ma.ensaj.proptech.exception;

import org.springframework.http.HttpStatus;

/**
 * Exception métier générique utilisée dans toute l'application.
 * Par défaut, elle correspond à un conflit métier (HTTP 409),
 * mais peut aussi signaler une donnée invalide (HTTP 400) ou une erreur externe (HTTP 502).
 */
public class BusinessException extends RuntimeException {

    private final HttpStatus status;

    public BusinessException(String message) {
        this(HttpStatus.CONFLICT, message);
    }

    public BusinessException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public BusinessException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public static BusinessException conflict(String message) {
        return new BusinessException(HttpStatus.CONFLICT, message);
    }

    public static BusinessException badRequest(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, message);
    }

    public static BusinessException badGateway(String message) {
        return new BusinessException(HttpStatus.BAD_GATEWAY, message);
    }

    public HttpStatus getStatus() {
        return status;
    }
}
