package ma.ensaj.proptech.controller.mvc;

import java.util.List;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.UtilisateurResponse;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.security.UtilisateurCourant;

/**
 * Injecte automatiquement les informations de l'utilisateur connecté et le chemin courant
 * dans toutes les vues Thymeleaf.
 */
@ControllerAdvice(basePackages = "ma.ensaj.proptech.controller.mvc")
@RequiredArgsConstructor
public class MvcModelAdvice {

    private final UtilisateurCourant utilisateurCourant;

    @ModelAttribute
    public void ajouterUtilisateurAuModele(Authentication authentication, HttpServletRequest request, Model model) {
        String uri = request.getRequestURI();
        String chemin = uri.substring(request.getContextPath().length());
        model.addAttribute("chemin", chemin);
        model.addAttribute("navigationCourante", chemin.startsWith("/patrimoine/") ? "patrimoine" : "dashboard");

        if (authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)) {
            try {
                Utilisateur u = utilisateurCourant.get();
                if (u != null && u.getRole() != null) {
                    String role = u.getRole().getNom();
                    UtilisateurResponse response = new UtilisateurResponse(u.getId(), u.getEmail(), u.isActif(), role);
                    model.addAttribute("utilisateur", response);
                    model.addAttribute("gestionnaire", "GESTIONNAIRE".equals(role));
                    model.addAttribute("accesPatrimoine", List.of("GESTIONNAIRE", "PROPRIETAIRE", "AGENT").contains(role));
                    model.addAttribute("roleEspace", role);
                    model.addAttribute("profilEmail", u.getEmail());
                    return;
                }
            } catch (RuntimeException ignored) {
                // Ne pas bloquer l'affichage des pages publiques (/, /login) si la session n'est plus valide.
            }
        }

        model.addAttribute("gestionnaire", false);
        model.addAttribute("accesPatrimoine", false);
    }
}
