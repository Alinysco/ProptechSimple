package ma.ensaj.proptech.security;

import java.util.Locale;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.AffectationAgentBienRepository;
import ma.ensaj.proptech.repository.jpa.IdentiteExterneRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;

/**
 * Point d'accès unique pour identifier l'utilisateur connecté et vérifier ses droits en base Oracle.
 * Remplace les anciens helpers dispersés (BienAccessService, MaintenanceAcces, ProfilService).
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UtilisateurCourant {

    private final UtilisateurRepository utilisateurRepository;
    private final IdentiteExterneRepository identiteExterneRepository;
    private final AffectationAgentBienRepository affectationRepository;

    /** Retourne l'utilisateur actuellement authentifié (session MVC, JWT ou OIDC Google). */
    public Utilisateur get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Utilisateur non authentifié.");
        }

        Utilisateur utilisateur;
        if (auth.getPrincipal() instanceof OidcUser oidcUser) {
            utilisateur = identiteExterneRepository
                .findByIssuerAndSubject(oidcUser.getIssuer().toString(), oidcUser.getSubject())
                .map(identite -> identite.getUtilisateur())
                .orElseThrow(() -> new AccessDeniedException("Identité externe introuvable."));
        } else {
            String email = auth.getName().trim().toLowerCase(Locale.ROOT);
            utilisateur = utilisateurRepository.findByEmail(email)
                .orElseThrow(() -> new AccessDeniedException("Utilisateur introuvable."));
        }

        if (!utilisateur.isActif()) {
            throw new AccessDeniedException("Compte désactivé.");
        }
        return utilisateur;
    }

    /** Charge un utilisateur actif par email (utile quand le contrôleur passe Principal.getName()). */
    public Utilisateur trouverActifParEmail(String email) {
        Utilisateur utilisateur = utilisateurRepository
            .findByEmail(email.trim().toLowerCase(Locale.ROOT))
            .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable."));

        if (!utilisateur.isActif()) {
            throw new AccessDeniedException("Compte désactivé.");
        }
        return utilisateur;
    }

    /** Vérifie que l'utilisateur connecté possède l'un des rôles autorisés. */
    public Utilisateur exigerRole(String... rolesAutorises) {
        Utilisateur utilisateur = get();
        if (!aRole(utilisateur, rolesAutorises)) {
            throw new AccessDeniedException("Accès refusé pour votre rôle.");
        }
        return utilisateur;
    }

    /** Vérifie que l'utilisateur identifié par email possède l'un des rôles autorisés. */
    public Utilisateur exigerRolePourEmail(String email, String... rolesAutorises) {
        Utilisateur utilisateur = trouverActifParEmail(email);
        if (!aRole(utilisateur, rolesAutorises)) {
            throw new AccessDeniedException("Accès refusé pour votre rôle.");
        }
        return utilisateur;
    }

    public boolean aRole(Utilisateur utilisateur, String... roles) {
        if (utilisateur == null || utilisateur.getRole() == null) {
            return false;
        }
        String roleActuel = utilisateur.getRole().getNom();
        for (String role : roles) {
            if (role.equals(roleActuel)) {
                return true;
            }
        }
        return false;
    }

    public Utilisateur verifierGestionnaire() {
        return exigerRole("GESTIONNAIRE");
    }

    public Utilisateur exigerAgent() {
        return exigerRole("AGENT");
    }

    public Utilisateur exigerCandidat() {
        return exigerRole("CANDIDAT");
    }

    public Utilisateur exigerParticipantVisites() {
        return exigerRole("AGENT", "CANDIDAT");
    }

    public void verifierAgent(Utilisateur utilisateur) {
        if (utilisateur == null || !utilisateur.isActif() || !aRole(utilisateur, "AGENT")) {
            throw new AccessDeniedException("Accès réservé aux agents actifs.");
        }
    }

    /**
     * Vérifie que l'utilisateur connecté a le droit de consulter ce bien :
     * - GESTIONNAIRE : tous les biens
     * - PROPRIETAIRE : uniquement ses propres biens
     * - AGENT : uniquement les biens auxquels il est activement affecté
     */
    public void verifierConsultationBien(Bien bien) {
        Utilisateur utilisateur = get();
        String role = utilisateur.getRole().getNom();

        if ("GESTIONNAIRE".equals(role)) {
            return;
        }
        if ("PROPRIETAIRE".equals(role) && bien.getProprietaire().getId().equals(utilisateur.getId())) {
            return;
        }
        if ("AGENT".equals(role)
                && affectationRepository.existsByBien_IdAndAgent_IdAndActifTrue(bien.getId(), utilisateur.getId())) {
            return;
        }

        throw new AccessDeniedException("Vous ne pouvez pas consulter ce bien.");
    }

    public void verifierConsultationProprietaire(Long proprietaireId) {
        Utilisateur utilisateur = get();
        String role = utilisateur.getRole().getNom();

        if ("GESTIONNAIRE".equals(role)) {
            return;
        }
        if ("PROPRIETAIRE".equals(role) && utilisateur.getId().equals(proprietaireId)) {
            return;
        }

        throw new AccessDeniedException("Accès aux biens de ce propriétaire interdit.");
    }
}
