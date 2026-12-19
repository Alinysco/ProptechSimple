package ma.ensaj.proptech.dto.response;

public record UtilisateurResponse(

    Long id,
    String email,
    boolean actif,
    String role

) {}