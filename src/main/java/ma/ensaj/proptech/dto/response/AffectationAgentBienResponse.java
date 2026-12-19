package ma.ensaj.proptech.dto.response;

public record AffectationAgentBienResponse(

    Long id,
    Long bienId,
    String bienReference,
    Long agentId,
    String agentEmail,
    boolean actif

) {}