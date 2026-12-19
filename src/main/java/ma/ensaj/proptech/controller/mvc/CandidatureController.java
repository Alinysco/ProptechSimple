package ma.ensaj.proptech.controller.mvc;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.DecisionCandidature;
import ma.ensaj.proptech.dto.request.DepotCandidature;
import ma.ensaj.proptech.dto.response.DossierResponse;
import ma.ensaj.proptech.entity.StatutCandidature;
import ma.ensaj.proptech.service.CandidatureService;
import ma.ensaj.proptech.service.PieceCandidatureService;

@Controller
@RequestMapping("/candidatures")
@RequiredArgsConstructor
public class CandidatureController {

    private final CandidatureService dossiers;
    private final PieceCandidatureService pieces;

    @GetMapping
    public String liste(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille,
            Model model) {
        Page<DossierResponse> pagination = dossiers.consulter(page, taille);
        Map<StatutCandidature, List<DossierResponse>> colonnes = new LinkedHashMap<>();
        for (DossierResponse dossier : pagination.getContent()) {
            List<DossierResponse> groupe = colonnes.get(dossier.statut());
            if (groupe == null) {
                groupe = new ArrayList<>();
                colonnes.put(dossier.statut(), groupe);
            }
            groupe.add(dossier);
        }
        model.addAttribute("pagination", pagination);
        model.addAttribute("colonnes", colonnes);
        model.addAttribute("etats", StatutCandidature.values());
        return "candidatures/pipeline";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("dossier", dossiers.detail(id));
        model.addAttribute("pieces", pieces.liste(id));
        return "candidatures/detail";
    }

    @PostMapping
    public String deposer(@Valid @ModelAttribute DepotCandidature formulaire, RedirectAttributes flash) {
        DossierResponse dossier = dossiers.deposer(formulaire);
        flash.addFlashAttribute("succes", "Votre dossier a été déposé.");
        return "redirect:/candidatures/" + dossier.id();
    }

    @PostMapping("/{id}/decision")
    public String decider(
            @PathVariable Long id,
            @Valid @ModelAttribute DecisionCandidature formulaire,
            RedirectAttributes flash) {
        dossiers.decider(id, formulaire);
        flash.addFlashAttribute("succes", "Décision enregistrée.");
        return "redirect:/candidatures/" + id;
    }

    @PostMapping("/{id}/pieces")
    public String joindre(
            @PathVariable Long id,
            @RequestParam MultipartFile fichier,
            RedirectAttributes flash) {
        pieces.ajouter(id, fichier);
        flash.addFlashAttribute("succes", "Justificatif ajouté.");
        return "redirect:/candidatures/" + id;
    }

    @GetMapping("/{id}/pieces/{piece}")
    public ResponseEntity<byte[]> telecharger(@PathVariable Long id, @PathVariable Long piece) {
        return pieces.telecharger(id, piece);
    }
}
