package ma.ensaj.proptech.controller.mvc;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.*;
import ma.ensaj.proptech.dto.response.DisponibiliteResponse;
import ma.ensaj.proptech.service.*;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
@RequestMapping("/patrimoine/biens/{id}/disponibilites")
public class DisponibiliteMvcController {
    private final DisponibiliteService service;
    private final BienService biens;
    private final PatrimoineLectureService lecture;

    @GetMapping
    public String liste(@PathVariable @Min(1) Long id, @RequestParam(defaultValue = "0") @Min(0) int page, Model model) {
        listeModel(id, page, model);
        model.addAttribute("verification", new VerificationDisponibiliteForm(null, null));
        return "patrimoine/disponibilites/liste";
    }

    private void listeModel(Long id, int page, Model model) {
        model.addAttribute("bien", biens.findById(id));
        model.addAttribute("disponibilites", service.findByBien(id, PageRequest.of(page, 20, Sort.by("debut", "id"))));
    }

    @GetMapping("/verifier")
    public String verifier(@PathVariable @Min(1) Long id,
            @Valid @ModelAttribute("verification") VerificationDisponibiliteForm form, BindingResult errors,
            Model model, HttpServletResponse response) {
        listeModel(id, 0, model);
        if (errors.hasErrors()) response.setStatus(400);
        else model.addAttribute("resultat", service.verifierDisponibilite(id, form.debut(), form.fin()));
        return "patrimoine/disponibilites/liste";
    }

    @GetMapping("/nouveau")
    public String nouveau(@PathVariable @Min(1) Long id, Model model) {
        model.addAttribute("bien", lecture.modifiable(id));
        model.addAttribute("form", new DisponibiliteCreateRequest(null, null, "", true));
        model.addAttribute("action", base(id));
        return "patrimoine/disponibilites/form";
    }

    @PostMapping
    public String creer(@PathVariable @Min(1) Long id, @Valid @ModelAttribute("form") DisponibiliteCreateRequest form,
            BindingResult errors, Model model, HttpServletResponse response, RedirectAttributes flash) {
        model.addAttribute("bien", lecture.modifiable(id));
        if (errors.hasErrors()) {
            response.setStatus(400);
            model.addAttribute("action", base(id));
            return "patrimoine/disponibilites/form";
        }
        service.create(id, form);
        flash.addFlashAttribute("succes", "La période a été ajoutée.");
        return "redirect:" + base(id);
    }

    @GetMapping("/{disponibiliteId}/modifier")
    public String modifier(@PathVariable @Min(1) Long id, @PathVariable @Min(1) Long disponibiliteId, Model model) {
        model.addAttribute("bien", lecture.modifiable(id));
        DisponibiliteResponse d = service.findById(id, disponibiliteId);
        model.addAttribute("form", new DisponibiliteUpdateRequest(d.debut(), d.fin(), d.motif(), d.bloquante()));
        model.addAttribute("action", base(id) + "/" + disponibiliteId + "/modifier");
        return "patrimoine/disponibilites/form";
    }

    @PostMapping("/{disponibiliteId}/modifier")
    public String modifier(@PathVariable @Min(1) Long id, @PathVariable @Min(1) Long disponibiliteId,
            @Valid @ModelAttribute("form") DisponibiliteUpdateRequest form, BindingResult errors,
            Model model, HttpServletResponse response, RedirectAttributes flash) {
        model.addAttribute("bien", lecture.modifiable(id));
        service.findById(id, disponibiliteId);
        if (errors.hasErrors()) {
            response.setStatus(400);
            model.addAttribute("action", base(id) + "/" + disponibiliteId + "/modifier");
            return "patrimoine/disponibilites/form";
        }
        service.update(id, disponibiliteId, form);
        flash.addFlashAttribute("succes", "La période a été mise à jour.");
        return "redirect:" + base(id);
    }

    @PostMapping("/{disponibiliteId}/supprimer")
    public String supprimer(@PathVariable @Min(1) Long id, @PathVariable @Min(1) Long disponibiliteId, RedirectAttributes flash) {
        service.delete(id, disponibiliteId);
        flash.addFlashAttribute("succes", "La période a été supprimée.");
        return "redirect:" + base(id);
    }

    private String base(Long id) { return "/patrimoine/biens/" + id + "/disponibilites"; }
}
