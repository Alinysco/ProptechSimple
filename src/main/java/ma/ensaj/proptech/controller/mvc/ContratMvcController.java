package ma.ensaj.proptech.controller.mvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.ContratAvenantRequest;
import ma.ensaj.proptech.dto.request.ContratCreateRequest;
import ma.ensaj.proptech.dto.request.OtpVerificationRequest;
import ma.ensaj.proptech.dto.response.ContratResponse;
import ma.ensaj.proptech.dto.response.OtpResponse;
import ma.ensaj.proptech.dto.response.VersionContratResponse;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.service.ContratService;
import ma.ensaj.proptech.service.PaiementService;

@Controller
@RequestMapping("/contrats")
@RequiredArgsConstructor
public class ContratMvcController {

    private final ContratService contratService;
    private final PaiementService paiementService;

    @GetMapping
    public String lister(
            @RequestParam(required = false) StatutContrat statut,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille,
            Model model) {

        PageRequest pageable = PageRequest.of(page, taille, Sort.by("id").descending());
        model.addAttribute("contrats", contratService.lister(statut, null, pageable));
        model.addAttribute("statutFiltre", statut);
        model.addAttribute("statuts", StatutContrat.values());
        return "contrats/liste";
    }

    @GetMapping("/nouveau")
    public String nouveau(@RequestParam(required = false) Long candidatureId, Model model) {
        List<ContratService.CandidatureOption> candidatures = contratService.listerCandidaturesAcceptees();
        LocalDate debutDefaut = LocalDate.now().withDayOfMonth(1);
        LocalDate finDefaut = debutDefaut.plusMonths(12).minusDays(1);
        Long bienId = null;
        Long locataireId = null;
        Long candIdSelectionnee = null;
        BigDecimal loyer = null;
        BigDecimal charges = BigDecimal.ZERO;

        if (candidatureId != null) {
            for (ContratService.CandidatureOption c : candidatures) {
                if (c.id().equals(candidatureId)) {
                    candIdSelectionnee = c.id();
                    bienId = c.bienId();
                    locataireId = c.candidatId();
                    loyer = c.loyerAnnonce();
                    charges = c.chargesAnnonce() != null ? c.chargesAnnonce() : BigDecimal.ZERO;
                    if (c.dateDisponibilite() != null) {
                        debutDefaut = c.dateDisponibilite().withDayOfMonth(1);
                        finDefaut = debutDefaut.plusMonths(12).minusDays(1);
                    }
                    break;
                }
            }
        }

        model.addAttribute(
            "form",
            new ContratCreateRequest(
                "",
                bienId,
                locataireId,
                candIdSelectionnee,
                debutDefaut,
                finDefaut,
                loyer,
                charges,
                5,
                ""
            )
        );
        model.addAttribute("candidaturesAcceptees", candidatures);
        return preparerFormulaireCreation(model);
    }

    @PostMapping
    public String creer(
            @Valid @ModelAttribute("form") ContratCreateRequest form,
            BindingResult errors,
            Model model,
            HttpServletResponse response,
            RedirectAttributes flash) {

        if (errors.hasErrors()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return preparerFormulaireCreation(model);
        }

        try {
            ContratResponse contrat = contratService.creer(form);
            flash.addFlashAttribute("succes", "Le contrat " + contrat.reference() + " a été créé en brouillon.");
            return "redirect:/contrats/" + contrat.id();
        } catch (BusinessException ex) {
            model.addAttribute("erreur", ex.getMessage());
            response.setStatus(ex.getStatus().value());
            return preparerFormulaireCreation(model);
        } catch (IllegalArgumentException ex) {
            model.addAttribute("erreur", ex.getMessage());
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return preparerFormulaireCreation(model);
        }
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable @Min(1) Long id, Model model) {
        ContratResponse contrat = contratService.trouverParId(id);
        model.addAttribute("contrat", contrat);
        model.addAttribute("versions", contratService.listerVersions(id));
        model.addAttribute("audits", contratService.listerAudit(id));
        model.addAttribute("echeances", paiementService.listerParContrat(id));

        if (!model.containsAttribute("avenantForm")) {
            VersionContratResponse vc = contrat.versionCourante();
            if (vc != null) {
                model.addAttribute(
                    "avenantForm",
                    new ContratAvenantRequest(
                        vc.dateDebut(),
                        vc.dateFin(),
                        vc.loyer(),
                        vc.charges(),
                        vc.jourEcheance(),
                        LocalDate.now().withDayOfMonth(1),
                        ""
                    )
                );
            }
        }
        return "contrats/detail";
    }

    @PostMapping("/{id}/valider")
    public String valider(@PathVariable @Min(1) Long id, RedirectAttributes flash) {
        try {
            contratService.valider(id);
            flash.addFlashAttribute("succes", "Le contrat a été validé.");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/contrats/" + id;
    }

    @PostMapping("/{id}/signer")
    public String signer(@PathVariable @Min(1) Long id, RedirectAttributes flash) {
        try {
            contratService.signer(id);
            flash.addFlashAttribute("succes", "Le contrat est signé et la période est réservée.");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/contrats/" + id;
    }

    @PostMapping("/{id}/otp")
    public String demanderOtp(@PathVariable @Min(1) Long id, RedirectAttributes flash) {
        try {
            OtpResponse otp = contratService.demanderOtpActivation(id);
            flash.addFlashAttribute("otpChallengeId", otp.challengeId());
            flash.addFlashAttribute(
                "succes",
                "Code OTP envoyé par e-mail (challenge #" + otp.challengeId() + "). Saisissez-le pour activer le contrat."
            );
        } catch (BusinessException ex) {
            flash.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/contrats/" + id;
    }

    @PostMapping("/{id}/activer")
    public String activer(
            @PathVariable @Min(1) Long id,
            @Valid @ModelAttribute("otpForm") OtpVerificationRequest otpForm,
            BindingResult errors,
            RedirectAttributes flash) {

        if (errors.hasErrors()) {
            flash.addFlashAttribute("erreur", "Veuillez saisir l'identifiant du challenge et un code OTP à 6 chiffres.");
            return "redirect:/contrats/" + id;
        }

        try {
            contratService.activer(id, otpForm);
            flash.addFlashAttribute("succes", "Le contrat est maintenant actif et les échéances mensuelles ont été générées.");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("otpChallengeId", otpForm.challengeId());
            flash.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/contrats/" + id;
    }

    @PostMapping("/{id}/avenants")
    public String creerAvenant(
            @PathVariable @Min(1) Long id,
            @Valid @ModelAttribute("avenantForm") ContratAvenantRequest avenantForm,
            BindingResult errors,
            RedirectAttributes flash) {

        if (errors.hasErrors()) {
            flash.addFlashAttribute("erreur", "Veuillez vérifier les champs de l'avenant (motif obligatoire, montants valides).");
            return "redirect:/contrats/" + id;
        }

        try {
            ContratResponse updated = contratService.creerAvenant(id, avenantForm);
            flash.addFlashAttribute(
                "succes",
                "Avenant enregistré (version " + updated.versionCourante().numero() + ")."
            );
        } catch (BusinessException | IllegalArgumentException ex) {
            flash.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/contrats/" + id;
    }

    @PostMapping("/{id}/annuler")
    public String annuler(
            @PathVariable @Min(1) Long id,
            @RequestParam(required = false) String motif,
            RedirectAttributes flash) {
        try {
            contratService.annuler(id, motif);
            flash.addFlashAttribute("succes", "Le contrat a été annulé.");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/contrats/" + id;
    }

    @PostMapping("/{id}/terminer")
    public String terminer(
            @PathVariable @Min(1) Long id,
            @RequestParam(required = false) String motif,
            RedirectAttributes flash) {
        try {
            contratService.terminer(id, motif);
            flash.addFlashAttribute("succes", "Le contrat a été marqué comme terminé.");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/contrats/" + id;
    }

    @PostMapping("/{id}/resilier")
    public String resilier(
            @PathVariable @Min(1) Long id,
            @RequestParam(required = false) String motif,
            RedirectAttributes flash) {
        try {
            contratService.resilier(id, motif);
            flash.addFlashAttribute("succes", "Le contrat a été résilié.");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("erreur", ex.getMessage());
        }
        return "redirect:/contrats/" + id;
    }

    private String preparerFormulaireCreation(Model model) {
        if (!model.containsAttribute("candidaturesAcceptees")) {
            model.addAttribute("candidaturesAcceptees", contratService.listerCandidaturesAcceptees());
        }
        model.addAttribute("biens", contratService.listerBiensActifs());
        model.addAttribute("locataires", contratService.listerLocatairesActifs());
        return "contrats/formulaire";
    }
}
