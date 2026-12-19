package ma.ensaj.proptech.controller.mvc;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.AffectationAgentBienRequest;
import ma.ensaj.proptech.dto.request.AffectationForm;
import ma.ensaj.proptech.security.UtilisateurCourant;
import ma.ensaj.proptech.service.AffectationAgentBienService;
import ma.ensaj.proptech.service.BienService;
import ma.ensaj.proptech.service.PatrimoineLectureService;

@Controller
@RequiredArgsConstructor
@RequestMapping("/patrimoine/biens/{id}/affectations")
public class AffectationMvcController {

    private final AffectationAgentBienService affectationService;
    private final BienService bienService;
    private final UtilisateurCourant utilisateurCourant;
    private final PatrimoineLectureService lecture;

    @GetMapping
    public String liste(
            @PathVariable @Min(1) Long id,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            Model model) {
        utilisateurCourant.verifierGestionnaire();
        model.addAttribute("bien", bienService.findById(id));
        model.addAttribute("affectations", affectationService.findHistoriqueByBien(id, PageRequest.of(page, 20, Sort.by("id"))));
        model.addAttribute("form", new AffectationForm(null));
        model.addAttribute("agents", lecture.eligibles("AGENT"));
        return "patrimoine/affectations/liste";
    }

    @PostMapping
    public String affecter(
            @PathVariable @Min(1) Long id,
            @Valid @ModelAttribute("form") AffectationForm form,
            BindingResult errors,
            Model model,
            HttpServletResponse response,
            RedirectAttributes flash) {
        lecture.modifiable(id);
        if (errors.hasErrors()) {
            model.addAttribute("bien", bienService.findById(id));
            model.addAttribute("affectations", affectationService.findHistoriqueByBien(id, PageRequest.of(0, 20, Sort.by("id"))));
            model.addAttribute("agents", lecture.eligibles("AGENT"));
            response.setStatus(400);
            return "patrimoine/affectations/liste";
        }
        affectationService.affecter(new AffectationAgentBienRequest(id, form.agentId()));
        flash.addFlashAttribute("succes", "L'agent est affecté au bien.");
        return "redirect:/patrimoine/biens/" + id + "/affectations";
    }

    @PostMapping("/{agentId}/retirer")
    public String retirer(
            @PathVariable @Min(1) Long id,
            @PathVariable @Min(1) Long agentId,
            RedirectAttributes flash) {
        affectationService.desaffecter(id, agentId);
        flash.addFlashAttribute("succes", "L'affectation est désactivée. Son historique est conservé.");
        return "redirect:/patrimoine/biens/" + id + "/affectations";
    }
}
