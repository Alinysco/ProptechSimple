package ma.ensaj.proptech.service;

import java.util.Locale;
import java.util.Optional;

import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.entity.IdentiteExterne;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.repository.jpa.IdentiteExterneRepository;
import ma.ensaj.proptech.repository.jpa.RoleRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;

@Service
@RequiredArgsConstructor
public class IdentiteExterneService {

    private final IdentiteExterneRepository identiteExterneRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final RoleRepository roleRepository;

    @Transactional
    public String authenticate(String issuer, String subject, String email, boolean emailVerified) {
        if (!emailVerified || email == null || email.isBlank()) {
            throw new OAuth2AuthenticationException(new OAuth2Error("email_not_verified"));
        }

        Optional<IdentiteExterne> existing = identiteExterneRepository.findByIssuerAndSubject(issuer, subject);
        if (existing.isPresent()) {
            Utilisateur utilisateur = existing.get().getUtilisateur();
            if (!utilisateur.isActif()) {
                throw new OAuth2AuthenticationException(new OAuth2Error("account_disabled"));
            }
            return utilisateur.getRole().getNom();
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        // Ne jamais fusionner automatiquement un compte OIDC avec un compte local existant.
        if (utilisateurRepository.existsByEmail(normalizedEmail)) {
            throw new OAuth2AuthenticationException(new OAuth2Error("account_link_required"));
        }

        Role role = roleRepository.findByNom("CANDIDAT")
            .orElseThrow(() -> new IllegalStateException("Rôle CANDIDAT introuvable."));

        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setEmail(normalizedEmail);
        utilisateur.setPasswordHash(null);
        utilisateur.setActif(true);
        utilisateur.setRole(role);
        utilisateurRepository.save(utilisateur);

        IdentiteExterne identite = new IdentiteExterne();
        identite.setIssuer(issuer);
        identite.setSubject(subject);
        identite.setUtilisateur(utilisateur);
        identiteExterneRepository.save(identite);

        return role.getNom();
    }
}
