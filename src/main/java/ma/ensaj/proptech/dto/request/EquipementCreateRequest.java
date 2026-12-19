package ma.ensaj.proptech.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EquipementCreateRequest(

    @NotBlank(message = "Le nom est obligatoire")
    @Size(max = 150)
    String nom,

    @NotBlank(message = "L'état est obligatoire")
    @Size(max = 150)
    String etat

) {}