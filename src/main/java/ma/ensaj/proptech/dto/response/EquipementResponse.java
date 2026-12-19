package ma.ensaj.proptech.dto.response;

public record EquipementResponse(

    Long id,

    String nom,

    String etat,

    Long bienId

) {}