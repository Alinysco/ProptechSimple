package ma.ensaj.proptech.controller.mvc;

import java.security.Principal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.IncidentResponse;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.service.IncidentService;
import ma.ensaj.proptech.service.InterventionService;

@Controller
@RequestMapping("/incidents")
@RequiredArgsConstructor
public class IncidentController {

    private final IncidentService incidentService;
    private final InterventionService interventionService;

    @GetMapping
    @PreAuthorize("hasAnyRole('LOCATAIRE','GESTIONNAIRE','PROPRIETAIRE')")
    public String liste(Principal principal, Authentication auth, Model model) {
        boolean gestionnaire = aRole(auth, "ROLE_GESTIONNAIRE");
        boolean proprietaire = aRole(auth, "ROLE_PROPRIETAIRE");
        if (gestionnaire) {
            model.addAttribute("incidents", incidentService.tous(principal.getName()));
        } else if (proprietaire) {
            model.addAttribute("incidents", incidentService.incidentsProprietaire(principal.getName()));
        } else {
            model.addAttribute("incidents", incidentService.mesIncidents(principal.getName()));
        }
        model.addAttribute("gestionnaire", gestionnaire);
        model.addAttribute("proprietaire", proprietaire);
        return "incidents/liste";
    }

    @GetMapping("/nouveau")
    @PreAuthorize("hasRole('LOCATAIRE')")
    public String formulaire(Principal principal, Model model) {
        model.addAttribute("biens", incidentService.biensSignalables(principal.getName()));
        model.addAttribute("categories", trier(Incident.CATEGORIES));
        model.addAttribute("priorites", trier(Incident.PRIORITES));
        return "incidents/nouveau";
    }

    @PostMapping
    @PreAuthorize("hasRole('LOCATAIRE')")
    public String signaler(
            @RequestParam Long bienId,
            @RequestParam String description,
            @RequestParam String categorie,
            @RequestParam String priorite,
            Principal principal,
            RedirectAttributes redirect) {
        try {
            IncidentResponse incident = incidentService.signaler(principal.getName(), bienId, description, categorie, priorite);
            redirect.addFlashAttribute("succes", "Incident signalé.");
            return "redirect:/incidents/" + incident.id();
        } catch (BusinessException | IllegalArgumentException ex) {
            redirect.addFlashAttribute("erreur", ex.getMessage());
            return "redirect:/incidents/nouveau";
        }
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('LOCATAIRE','GESTIONNAIRE','PRESTATAIRE','PROPRIETAIRE')")
    public String detail(@PathVariable Long id, Principal principal, Authentication auth, Model model) {
        boolean gestionnaire = aRole(auth, "ROLE_GESTIONNAIRE");
        boolean proprietaire = aRole(auth, "ROLE_PROPRIETAIRE");
        model.addAttribute("incident", incidentService.detail(id, principal.getName()));
        model.addAttribute("gestionnaire", gestionnaire);
        model.addAttribute("proprietaire", proprietaire);

        if (gestionnaire || proprietaire) {
            model.addAttribute("interventions", interventionService.parIncident(id, principal.getName()));
        }
        if (gestionnaire) {
            model.addAttribute("prestataires", interventionService.prestataires(principal.getName()));
            model.addAttribute("categories", trier(Incident.CATEGORIES));
            model.addAttribute("priorites", trier(Incident.PRIORITES));
        }
        return "incidents/detail";
    }

    @PostMapping("/{id}/classer")
    @PreAuthorize("hasRole('GESTIONNAIRE')")
    public String classer(
            @PathVariable Long id,
            @RequestParam String categorie,
            @RequestParam String priorite,
            Principal principal,
            RedirectAttributes redirect) {
        try {
            incidentService.classer(id, principal.getName(), categorie, priorite);
            redirect.addFlashAttribute("succes", "Incident classé.");
        } catch (BusinessException | IllegalArgumentException ex) {
            redirect.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/incidents/" + id;
    }

    @PostMapping("/{id}/affecter")
    @PreAuthorize("hasRole('GESTIONNAIRE')")
    public String affecter(
            @PathVariable Long id,
            @RequestParam Long prestataireId,
            @RequestParam(required = false) String description,
            Principal principal,
            RedirectAttributes redirect) {
        try {
            interventionService.affecter(id, prestataireId, description, principal.getName());
            redirect.addFlashAttribute("succes", "Prestataire affecté.");
        } catch (BusinessException | IllegalArgumentException ex) {
            redirect.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/incidents/" + id;
    }

    @PostMapping("/{id}/cloturer")
    @PreAuthorize("hasRole('GESTIONNAIRE')")
    public String cloturer(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        try {
            incidentService.cloturer(id, principal.getName());
            redirect.addFlashAttribute("succes", "Incident clôturé.");
        } catch (BusinessException | IllegalArgumentException ex) {
            redirect.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/incidents/" + id;
    }

    private boolean aRole(Authentication auth, String role) {
        for (GrantedAuthority authority : auth.getAuthorities()) {
            if (role.equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    private List<String> trier(java.util.Set<String> valeurs) {
        List<String> liste = new ArrayList<>(valeurs);
        Collections.sort(liste);
        return liste;
    }
}
