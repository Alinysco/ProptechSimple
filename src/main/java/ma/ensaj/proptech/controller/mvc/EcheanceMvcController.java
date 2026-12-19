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

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.PaiementCreateRequest;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.service.PaiementService;

@Controller
@RequestMapping("/echeances")
@RequiredArgsConstructor
public class EcheanceMvcController {

    private final PaiementService paiementService;

    @GetMapping
    public String lister(
            @RequestParam(required = false) @Min(1) Long contratId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille,
            Model model) {

        PageRequest pageable = PageRequest.of(page, taille, Sort.by("dateLimite").ascending());
        model.addAttribute("echeances", paiementService.listerEcheances(contratId, pageable));
        model.addAttribute("contratIdFiltre", contratId);
        return "echeances/liste";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable @Min(1) Long id, Model model) {
        model.addAttribute("echeance", paiementService.trouverEcheanceParId(id));
        if (!model.containsAttribute("paiementForm")) {
            model.addAttribute("paiementForm", new PaiementCreateRequest(null, "VIREMENT", "", ""));
        }
        return "echeances/detail";
    }

    @PostMapping("/{id}/paiements")
    public String declarerPaiement(
            @PathVariable @Min(1) Long id,
            @Valid @ModelAttribute("paiementForm") PaiementCreateRequest paiementForm,
            BindingResult errors,
            RedirectAttributes flash) {

        if (errors.hasErrors()) {
            flash.addFlashAttribute("erreur", "Veuillez saisir un montant strictement positif et valide.");
            return "redirect:/echeances/" + id;
        }

        try {
            paiementService.declarerPaiement(id, paiementForm);
            flash.addFlashAttribute("succes", "Paiement déclaré avec succès (en attente de confirmation).");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/echeances/" + id;
    }

    @PostMapping("/paiements/{paiementId}/confirmer")
    public String confirmerPaiement(
            @PathVariable @Min(1) Long paiementId,
            @RequestParam @Min(1) Long echeanceId,
            RedirectAttributes flash) {

        try {
            paiementService.confirmerPaiement(paiementId);
            flash.addFlashAttribute("succes", "Paiement confirmé. Le solde de l'échéance a été mis à jour.");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/echeances/" + echeanceId;
    }

    @PostMapping("/paiements/{paiementId}/refuser")
    public String refuserPaiement(
            @PathVariable @Min(1) Long paiementId,
            @RequestParam @Min(1) Long echeanceId,
            @RequestParam(required = false) String motif,
            RedirectAttributes flash) {

        try {
            paiementService.refuserPaiement(paiementId, motif);
            flash.addFlashAttribute("succes", "Paiement marqué comme refusé.");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/echeances/" + echeanceId;
    }
}
