package ma.ensaj.proptech.controller.api;

import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.LoginRequest;
import ma.ensaj.proptech.dto.response.LoginResponse;
import ma.ensaj.proptech.dto.response.ApiErrorResponse;
import ma.ensaj.proptech.exception.UnauthorizedException;
import ma.ensaj.proptech.service.AuthService;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Authentification", description = "Connexion locale et obtention d'un JWT pour les API REST.")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Se connecter et obtenir un JWT", description = "Accessible sans JWT. Le jeton retourné ne donne que les droits du compte connecté.")
    @ApiResponse(responseCode = "200", description = "JWT émis ; expiresIn est exprimé en secondes.")
    @ApiResponse(responseCode = "400", description = "Données de connexion invalides.", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "401", description = "Identifiants invalides.", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        try {
            return authService.login(request);
        } catch (AuthenticationException ex) {
            throw new UnauthorizedException("Identifiants invalides.");
        }
    }
}
