package ma.ensaj.proptech.exception;

/**
 * Exception levée lorsqu'une authentification technique échoue (ex: signature HMAC invalide).
 */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
