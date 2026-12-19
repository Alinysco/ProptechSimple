package ma.ensaj.proptech.controller.mvc;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.*;
import ma.ensaj.proptech.dto.response.EquipementResponse;
import ma.ensaj.proptech.service.*;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
@RequestMapping("/patrimoine/biens/{id}/equipements")
public class EquipementMvcController {
    private final EquipementService service;
    private final BienService biens;
    private final PatrimoineLectureService lecture;

    @GetMapping
    public String liste(@PathVariable @Min(1) Long id, @RequestParam(defaultValue = "0") @Min(0) int page, Model model) {
        model.addAttribute("bien", biens.findById(id));
        model.addAttribute("equipements", service.findByBien(id, PageRequest.of(page, 20, Sort.by("id"))));
        return "patrimoine/equipements/liste";
    }

    @GetMapping("/nouveau")
    public String nouveau(@PathVariable @Min(1) Long id, Model model) {
        model.addAttribute("bien", lecture.modifiable(id));
        model.addAttribute("form", new EquipementCreateRequest("", ""));
        model.addAttribute("action", "/patrimoine/biens/" + id + "/equipements");
        return "patrimoine/equipements/form";
    }

    @PostMapping
    public String creer(@PathVariable @Min(1) Long id, @Valid @ModelAttribute("form") EquipementCreateRequest form,
            BindingResult errors, Model model, HttpServletResponse response, RedirectAttributes flash) {
        model.addAttribute("bien", lecture.modifiable(id));
        if (errors.hasErrors()) {
            model.addAttribute("action", "/patrimoine/biens/" + id + "/equipements");
            response.setStatus(400);
            return "patrimoine/equipements/form";
        }
        service.create(id, form);
        flash.addFlashAttribute("succes", "L'équipement a été ajouté.");
        return retour(id);
    }

    @GetMapping("/{equipementId}/modifier")
    public String modifier(@PathVariable @Min(1) Long id, @PathVariable @Min(1) Long equipementId, Model model) {
        model.addAttribute("bien", lecture.modifiable(id));
        EquipementResponse e = service.findById(id, equipementId);
        model.addAttribute("form", new EquipementUpdateRequest(e.nom(), e.etat()));
        model.addAttribute("action", "/patrimoine/biens/" + id + "/equipements/" + equipementId + "/modifier");
        return "patrimoine/equipements/form";
    }

    @PostMapping("/{equipementId}/modifier")
    public String modifier(@PathVariable @Min(1) Long id, @PathVariable @Min(1) Long equipementId,
            @Valid @ModelAttribute("form") EquipementUpdateRequest form, BindingResult errors,
            Model model, HttpServletResponse response, RedirectAttributes flash) {
        model.addAttribute("bien", lecture.modifiable(id));
        service.findById(id, equipementId);
        if (errors.hasErrors()) {
            model.addAttribute("action", "/patrimoine/biens/" + id + "/equipements/" + equipementId + "/modifier");
            response.setStatus(400);
            return "patrimoine/equipements/form";
        }
        service.update(id, equipementId, form);
        flash.addFlashAttribute("succes", "L'équipement a été mis à jour.");
        return retour(id);
    }

    @PostMapping("/{equipementId}/supprimer")
    public String supprimer(@PathVariable @Min(1) Long id, @PathVariable @Min(1) Long equipementId, RedirectAttributes flash) {
        service.delete(id, equipementId);
        flash.addFlashAttribute("succes", "L'équipement a été supprimé.");
        return retour(id);
    }

    private String retour(Long id) { return "redirect:/patrimoine/biens/" + id + "/equipements"; }
}
