package ma.ensaj.proptech.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.util.ReflectionTestUtils;

import ma.ensaj.proptech.config.JwtConfig;

import ma.ensaj.proptech.dto.request.RegisterRequest;
import ma.ensaj.proptech.dto.response.UtilisateurResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.repository.jpa.AffectationAgentBienRepository;
import ma.ensaj.proptech.repository.jpa.ChallengeOtpRepository;
import ma.ensaj.proptech.repository.jpa.IdentiteExterneRepository;
import ma.ensaj.proptech.repository.jpa.RoleRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.service.EmailService;
import ma.ensaj.proptech.service.OtpService;
import ma.ensaj.proptech.service.UtilisateurService;

/** Tests unitaires simples pour la sécurité, l'inscription CANDIDAT et le hachage OTP. */
class SecurityAndOtpTest {

    @AfterEach
    void nettoyerSecurite() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void inscriptionCreeUnCompteCandidatEtRefuseLesDoublons() {
        UtilisateurRepository userRepo = mock(UtilisateurRepository.class);
        RoleRepository roleRepo = mock(RoleRepository.class);
        UtilisateurService service = new UtilisateurService(userRepo, roleRepo, new BCryptPasswordEncoder());

        Role candidat = new Role();
        candidat.setId(6L);
        candidat.setNom("CANDIDAT");

        when(userRepo.existsByEmail("alice@test.ma")).thenReturn(false);
        when(roleRepo.findByNom("CANDIDAT")).thenReturn(Optional.of(candidat));
        when(userRepo.save(any(Utilisateur.class))).thenAnswer(inv -> {
            Utilisateur u = inv.getArgument(0);
            u.setId(10L);
            return u;
        });

        UtilisateurResponse cree = service.register(new RegisterRequest("  Alice@Test.ma ", "Secret123!"));
        assertEquals("alice@test.ma", cree.email());
        assertEquals("CANDIDAT", cree.role());
        assertTrue(cree.actif());

        when(userRepo.existsByEmail("alice@test.ma")).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.register(new RegisterRequest("alice@test.ma", "Secret123!")));
    }

    @Test
    void utilisateurCourantControleLesRolesEtAccesAuBien() {
        UtilisateurRepository userRepo = mock(UtilisateurRepository.class);
        IdentiteExterneRepository extRepo = mock(IdentiteExterneRepository.class);
        AffectationAgentBienRepository affRepo = mock(AffectationAgentBienRepository.class);
        UtilisateurCourant courant = new UtilisateurCourant(userRepo, extRepo, affRepo);

        Role propRole = new Role();
        propRole.setNom("PROPRIETAIRE");
        Utilisateur prop = new Utilisateur();
        prop.setId(5L);
        prop.setEmail("prop@test.ma");
        prop.setActif(true);
        prop.setRole(propRole);

        SecurityContextHolder.getContext().setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated("prop@test.ma", null, List.of())
        );
        when(userRepo.findByEmail("prop@test.ma")).thenReturn(Optional.of(prop));

        assertEquals(5L, courant.get().getId());
        assertThrows(AccessDeniedException.class, courant::verifierGestionnaire);

        Bien monBien = new Bien();
        monBien.setId(1L);
        monBien.setProprietaire(prop);
        courant.verifierConsultationBien(monBien);

        Utilisateur autre = new Utilisateur();
        autre.setId(99L);
        Bien autreBien = new Bien();
        autreBien.setId(2L);
        autreBien.setProprietaire(autre);
        assertThrows(AccessDeniedException.class, () -> courant.verifierConsultationBien(autreBien));
    }

    @Test
    void otpServiceVerifieUnCodeValideEtRejetteUnMauvaisCode() {
        OtpService otpService = new OtpService(
            mock(ChallengeOtpRepository.class),
            mock(UtilisateurRepository.class),
            mock(EmailService.class)
        );
        String secret32Bytes = Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes());
        ReflectionTestUtils.setField(otpService, "secret", secret32Bytes);

        String hash = otpService.calculerHash(42L, "123456");
        assertTrue(otpService.verifierHash(42L, "123456", hash));
        assertFalse(otpService.verifierHash(42L, "999999", hash));
        assertFalse(otpService.verifierHash(43L, "123456", hash));
    }

    @Test
    void jwtConfigEtJwtServiceValidentSignatureExpirationIssuerEtClaims() {
        String secret32Bytes = Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes());
        String autreSecret32Bytes = Base64.getEncoder().encodeToString("fedcba9876543210fedcba9876543210".getBytes());

        JwtConfig config = new JwtConfig();
        ReflectionTestUtils.setField(config, "secret", secret32Bytes);
        ReflectionTestUtils.setField(config, "issuer", "proptech");

        SecretKey key = config.jwtSecretKey();
        JwtEncoder encoder = config.jwtEncoder(key);
        JwtDecoder decoder = config.jwtDecoder(key);

        JwtService jwtService = new JwtService(encoder);
        ReflectionTestUtils.setField(jwtService, "expiration", 3600L);
        ReflectionTestUtils.setField(jwtService, "issuer", "proptech");

        UsernamePasswordAuthenticationToken auth = UsernamePasswordAuthenticationToken.authenticated(
            "gest@test.ma", null, List.of(new SimpleGrantedAuthority("ROLE_GESTIONNAIRE"))
        );
        String token = jwtService.generateToken(auth);
        Jwt decoded = decoder.decode(token);
        assertEquals("gest@test.ma", decoded.getSubject());
        assertEquals(List.of("ROLE_GESTIONNAIRE"), decoded.getClaimAsStringList("roles"));

        // Mauvais secret -> rejeté
        JwtConfig autreConfig = new JwtConfig();
        ReflectionTestUtils.setField(autreConfig, "secret", autreSecret32Bytes);
        ReflectionTestUtils.setField(autreConfig, "issuer", "proptech");
        JwtDecoder autreDecoder = autreConfig.jwtDecoder(autreConfig.jwtSecretKey());
        assertThrows(JwtException.class, () -> autreDecoder.decode(token));

        // Token expiré -> rejeté
        JwtClaimsSet claimsExpires = JwtClaimsSet.builder()
            .issuer("proptech")
            .issuedAt(Instant.now().minusSeconds(7200))
            .expiresAt(Instant.now().minusSeconds(3600))
            .subject("gest@test.ma")
            .build();
        String tokenExpire = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claimsExpires))
            .getTokenValue();
        assertThrows(JwtException.class, () -> decoder.decode(tokenExpire));

        // Mauvais issuer -> rejeté
        JwtClaimsSet claimsMauvaisIssuer = JwtClaimsSet.builder()
            .issuer("autre-app")
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(3600))
            .subject("gest@test.ma")
            .build();
        String tokenMauvaisIssuer = encoder.encode(
            JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claimsMauvaisIssuer)
        ).getTokenValue();
        assertThrows(JwtException.class, () -> decoder.decode(tokenMauvaisIssuer));

        // Claim exp manquant -> rejeté
        JwtClaimsSet claimsSansExp = JwtClaimsSet.builder()
            .issuer("proptech")
            .issuedAt(Instant.now())
            .subject("gest@test.ma")
            .build();
        String tokenSansExp = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claimsSansExp))
            .getTokenValue();
        assertThrows(JwtException.class, () -> decoder.decode(tokenSansExp));

        // Secret trop court -> rejeté
        JwtConfig court = new JwtConfig();
        ReflectionTestUtils.setField(court, "secret", Base64.getEncoder().encodeToString("trop-court".getBytes()));
        assertThrows(IllegalStateException.class, court::jwtSecretKey);
    }
}
