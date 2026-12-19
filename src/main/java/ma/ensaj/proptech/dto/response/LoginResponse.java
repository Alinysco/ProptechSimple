package ma.ensaj.proptech.dto.response;

public record LoginResponse(
    String accessToken,
    String tokenType,
    long expiresIn

) {}