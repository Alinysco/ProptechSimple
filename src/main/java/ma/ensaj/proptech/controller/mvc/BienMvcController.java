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
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.BienCreateRequest;
import ma.ensaj.proptech.dto.request.BienUpdateRequest;
import ma.ensaj.proptech.dto.response.BienResponse;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.security.UtilisateurCourant;
import ma.ensaj.proptech.service.AffectationAgentBienService;
import ma.ensaj.proptech.service.BienService;
import ma.ensaj.proptech.service.DisponibiliteService;
import ma.ensaj.proptech.service.DocumentService;
import ma.ensaj.proptech.service.EquipementService;
import ma.ensaj.proptech.service.PatrimoineLectureService;
import ma.ensaj.proptech.service.PatrimoineLectureService.Statut;

@Controller
@RequiredArgsConstructor
@RequestMapping("/patrimoine/biens")
public class BienMvcController {

    private final BienService bienService;
    private final PatrimoineLectureService lecture;
    private final UtilisateurCourant utilisateurCourant;
    private final EquipementService equipementService;
    private final DisponibiliteService disponibiliteService;
    private final DocumentService documentService;
    private final AffectationAgentBienService affectationService;

    @GetMapping
    public String liste(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "ACTIFS") Statut statut,
            Model model) {
        model.addAttribute("biens", lecture.lister(statut, PageRequest.of(page, 20, Sort.by("id"))));
        model.addAttribute("statut", statut);
        return "patrimoine/biens/liste";
    }

    @GetMapping("/nouveau")
    public String nouveau(Model model) {
        utilisateurCourant.verifierGestionnaire();
        model.addAttribute("form", new BienCreateRequest("", "", "", "", null, null));
        model.addAttribute("proprietaires", lecture.eligibles("PROPRIETAIRE"));
        return "patrimoine/biens/creation";
    }

    @PostMapping
    public String creer(
            @Valid @ModelAttribute("form") BienCreateRequest form,
            BindingResult errors,
            Model model,
            HttpServletResponse response,
            RedirectAttributes flash) {
        utilisateurCourant.verifierGestionnaire();

        if (!errors.hasErrors()) {
            try {
                BienResponse bien = bienService.create(form);
                flash.addFlashAttribute("succes", "Le bien a été créé.");
                return "redirect:/patrimoine/biens/" + bien.id();
            } catch (BusinessException ex) {
                errors.rejectValue("reference", "duplicate", ex.getMessage());
                response.setStatus(409);
                model.addAttribute("proprietaires", lecture.eligibles("PROPRIETAIRE"));
                return "patrimoine/biens/creation";
            }
        }

        response.setStatus(400);
        model.addAttribute("proprietaires", lecture.eligibles("PROPRIETAIRE"));
        return "patrimoine/biens/creation";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable @Min(1) Long id, Model model) {
        model.addAttribute("bien", bienService.findById(id));
        model.addAttribute("proprietaireEmail", lecture.proprietaire(id));

        PageRequest page = PageRequest.of(0, 5, Sort.by("id"));
        model.addAttribute("equipements", equipementService.findByBien(id, page));
        model.addAttribute("disponibilites", disponibiliteService.findByBien(id, page));
        model.addAttribute("documents", documentService.findByBien(id, page));
        if (utilisateurCourant.aRole(utilisateurCourant.get(), "GESTIONNAIRE")) {
            model.addAttribute("affectations", affectationService.findHistoriqueByBien(id, page));
        }
        return "patrimoine/biens/detail";
    }

    @GetMapping("/{id}/modifier")
    public String modifierForm(@PathVariable @Min(1) Long id, Model model) {
        BienResponse bien = lecture.modifiable(id);
        model.addAttribute("bien", bien);
        model.addAttribute("form", new BienUpdateRequest(bien.adresse(), bien.ville(), bien.type(), bien.surface()));
        return "patrimoine/biens/modification";
    }

    @PostMapping("/{id}/modifier")
    public String modifier(
            @PathVariable @Min(1) Long id,
            @Valid @ModelAttribute("form") BienUpdateRequest form,
            BindingResult errors,
            Model model,
            HttpServletResponse response,
            RedirectAttributes flash) {
        model.addAttribute("bien", lecture.modifiable(id));
        if (errors.hasErrors()) {
            response.setStatus(400);
            return "patrimoine/biens/modification";
        }
        bienService.update(id, form);
        flash.addFlashAttribute("succes", "Les informations du bien ont été mises à jour.");
        return "redirect:/patrimoine/biens/" + id;
    }

    @PostMapping("/{id}/archiver")
    public String archiver(
            @PathVariable @Min(1) Long id,
            @RequestParam @AssertTrue Boolean confirmation,
            RedirectAttributes flash) {
        try {
            bienService.archiver(id);
            flash.addFlashAttribute("succes", "Le bien est archivé. Son historique est conservé.");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/patrimoine/biens/" + id;
    }
}
