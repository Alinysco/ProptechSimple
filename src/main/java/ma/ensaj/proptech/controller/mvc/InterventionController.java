package ma.ensaj.proptech.controller.mvc;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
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
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.service.InterventionService;

@Controller
@RequestMapping("/interventions")
@RequiredArgsConstructor
public class InterventionController {

    private final InterventionService interventionService;

    @GetMapping
    @PreAuthorize("hasAnyRole('PRESTATAIRE','GESTIONNAIRE','PROPRIETAIRE')")
    public String liste(Principal principal, Authentication auth, Model model) {
        boolean gestionnaire = aRole(auth, "ROLE_GESTIONNAIRE");
        boolean proprietaire = aRole(auth, "ROLE_PROPRIETAIRE");
        if (gestionnaire) {
            model.addAttribute("interventions", interventionService.toutes(principal.getName()));
        } else if (proprietaire) {
            model.addAttribute("interventions", interventionService.interventionsProprietaire(principal.getName()));
        } else {
            model.addAttribute("interventions", interventionService.mesInterventions(principal.getName()));
        }
        model.addAttribute("gestionnaire", gestionnaire);
        model.addAttribute("proprietaire", proprietaire);
        return "interventions/liste";
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('PRESTATAIRE','GESTIONNAIRE','PROPRIETAIRE')")
    public String detail(@PathVariable Long id, Principal principal, Authentication auth, Model model) {
        boolean gestionnaire = aRole(auth, "ROLE_GESTIONNAIRE");
        model.addAttribute("intervention", interventionService.detail(id, principal.getName()));
        model.addAttribute("historiqueRapports", interventionService.historiqueRapports(id, principal.getName()));
        model.addAttribute("gestionnaire", gestionnaire);

        if (gestionnaire) {
            model.addAttribute("corrections", interventionService.corrections(id, principal.getName()));
        }
        return "interventions/detail";
    }

    @PostMapping("/{id}/avancer")
    @PreAuthorize("hasRole('PRESTATAIRE')")
    public String avancer(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateDebut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFin,
            @RequestParam(required = false) String rapport,
            @RequestParam(required = false) String checklist,
            @RequestParam(required = false) String referencesPieces,
            @RequestParam(required = false) BigDecimal cout,
            Principal principal,
            RedirectAttributes redirect) {
        try {
            interventionService.avancer(id, principal.getName(), dateDebut, dateFin, rapport, cout, checklist, referencesPieces, null);
            redirect.addFlashAttribute("succes", "Intervention mise à jour.");
        } catch (BusinessException | IllegalArgumentException ex) {
            redirect.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/interventions/" + id;
    }

    @PostMapping("/{id}/cloturer")
    @PreAuthorize("hasRole('GESTIONNAIRE')")
    public String cloturer(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        try {
            interventionService.cloturer(id, principal.getName());
            redirect.addFlashAttribute("succes", "Intervention clôturée.");
        } catch (BusinessException | IllegalArgumentException ex) {
            redirect.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/interventions/" + id;
    }

    @PostMapping("/{id}/corriger")
    @PreAuthorize("hasRole('GESTIONNAIRE')")
    public String corriger(
            @PathVariable Long id,
            @RequestParam String motif,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateDebut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFin,
            @RequestParam(required = false) String rapport,
            @RequestParam(required = false) String checklist,
            @RequestParam(required = false) String referencesPieces,
            @RequestParam(required = false) BigDecimal cout,
            Principal principal,
            RedirectAttributes redirect) {
        try {
            interventionService.corriger(id, principal.getName(), motif, dateDebut, dateFin, rapport, cout, checklist, referencesPieces, null);
            redirect.addFlashAttribute("succes", "Correction enregistrée.");
        } catch (BusinessException | IllegalArgumentException ex) {
            redirect.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/interventions/" + id;
    }

    @PostMapping("/{id}/relancer-rapport")
    @PreAuthorize("hasRole('GESTIONNAIRE')")
    public String relancerRapport(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        try {
            interventionService.relancerSynchronisationRapport(id, principal.getName());
            redirect.addFlashAttribute("succes", "Synchronisation du rapport relancée.");
        } catch (BusinessException | IllegalArgumentException ex) {
            redirect.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/interventions/" + id;
    }

    private boolean aRole(Authentication auth, String role) {
        for (GrantedAuthority authority : auth.getAuthorities()) {
            if (role.equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }
}
