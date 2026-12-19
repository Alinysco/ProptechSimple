package ma.ensaj.proptech.controller.mvc;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StringUtils;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.AnnonceFormulaire;
import ma.ensaj.proptech.dto.request.FiltreCatalogue;
import ma.ensaj.proptech.dto.response.AnnonceResponse;
import ma.ensaj.proptech.dto.response.BienOptionResponse;
import ma.ensaj.proptech.entity.StatutAnnonce;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.security.UtilisateurCourant;
import ma.ensaj.proptech.service.AnnonceService;
import ma.ensaj.proptech.service.PhotoAnnonceService;
import ma.ensaj.proptech.service.PhotoAnnonceService.PhotoContenu;

@Controller
@RequestMapping("/annonces")
@RequiredArgsConstructor
public class AnnonceController {

    private final AnnonceService annonces;
    private final PhotoAnnonceService photos;
    private final UtilisateurCourant courant;

    @GetMapping("/{id}/photos/{photoId}")
    public ResponseEntity<byte[]> photo(@PathVariable Long id, @PathVariable Long photoId) {
        PhotoContenu photo = photos.lire(id, photoId);
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.parseMediaType(photo.typeContenu()))
            .body(photo.donnees());
    }

    @GetMapping({"", "/mes-brouillons"})
    public String mesBrouillons(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille,
            Model model) {
        return mesAnnonces(StatutAnnonce.BROUILLON, page, taille, model);
    }

    @GetMapping("/mes-annonces")
    public String mesAnnonces(
            @RequestParam(defaultValue = "BROUILLON") StatutAnnonce statut,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille,
            Model model) {
        Page<AnnonceResponse> resultats = annonces.listerMesAnnonces(statut, page, taille);
        model.addAttribute("statut", statut);
        model.addAttribute("etats", StatutAnnonce.values());
        model.addAttribute("pagination", resultats);
        model.addAttribute("couvertures", photos.couvertures(resultats));
        return "annonces/mes-brouillons";
    }

    @GetMapping("/catalogue")
    public String catalogue(
            @Valid @ModelAttribute("filtre") FiltreCatalogue filtre,
            BindingResult erreurs,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille,
            Model model,
            HttpServletResponse reponse) {
        if (erreurs.hasErrors()) {
            courant.exigerParticipantVisites();
            reponse.setStatus(400);
        } else {
            Page<AnnonceResponse> resultats = annonces.catalogue(filtre, page, taille);
            model.addAttribute("pagination", resultats);
            model.addAttribute("couvertures", photos.couvertures(resultats));
        }
        model.addAttribute("typesBiens", annonces.listerTypesBiens());
        return "annonces/catalogue";
    }

    @GetMapping("/nouveau")
    public String nouveau(@RequestParam(defaultValue = "0") int biensPage, Model model) {
        model.addAttribute("formulaire", new AnnonceFormulaire());
        chargerBiens(model, biensPage);
        return "annonces/formulaire";
    }

    @GetMapping("/{id}/modifier")
    public String formulaireModification(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int biensPage,
            Model model) {
        AnnonceResponse annonce = annonces.consulterMonBrouillon(id);
        model.addAttribute("annonceId", id);
        model.addAttribute("formulaire", AnnonceService.toFormulaire(annonce));
        model.addAttribute("bienSelectionne", annonce.bien());
        chargerBiens(model, biensPage);
        return "annonces/formulaire";
    }

    @PostMapping({"", "/{annonceId}/modifier"})
    public String enregistrer(
            @PathVariable(required = false) Long annonceId,
            @Valid @ModelAttribute("formulaire") AnnonceFormulaire formulaire,
            BindingResult resultat,
            @RequestParam(required = false) List<MultipartFile> fichiers,
            @RequestParam(required = false) List<Long> retraits,
            @RequestParam(defaultValue = "") String principale,
            @RequestParam(defaultValue = "") String versionPhotos,
            @RequestParam(defaultValue = "0") int biensPage,
            Model model) {
        if (annonceId != null) {
            AnnonceResponse existante = annonces.consulterMonBrouillon(annonceId);
            model.addAttribute("annonceId", annonceId);
            model.addAttribute("bienSelectionne", existante.bien());
        }
        chargerBiens(model, biensPage);

        if (!resultat.hasErrors()) {
            try {
                List<MultipartFile> fichiersValides = new ArrayList<>();
                if (fichiers != null) {
                    for (MultipartFile f : fichiers) {
                        if (!f.isEmpty() || StringUtils.hasText(f.getOriginalFilename())) {
                            fichiersValides.add(f);
                        }
                    }
                }
                AnnonceResponse annonce = photos.enregistrer(
                    annonceId, formulaire, fichiersValides,
                    retraits == null ? List.of() : retraits,
                    principale, versionPhotos
                );
                return "redirect:/annonces/" + annonce.id();
            } catch (IllegalArgumentException e) {
                resultat.reject("annonce.invalide", e.getMessage());
            }
        }
        return "annonces/formulaire";
    }

    @PostMapping("/{id}/publier")
    public String publier(@PathVariable Long id, RedirectAttributes flash) {
        try {
            annonces.publier(id);
            flash.addFlashAttribute("succes", "Votre annonce a été publiée.");
        } catch (BusinessException e) {
            flash.addFlashAttribute("refus", e.getMessage());
        }
        return "redirect:/annonces/" + id;
    }

    @PostMapping("/{id}/desactiver")
    public String desactiver(@PathVariable Long id, RedirectAttributes flash) {
        try {
            annonces.desactiver(id);
            flash.addFlashAttribute("succes", "Annonce désactivée. Elle a été retirée du catalogue.");
        } catch (BusinessException e) {
            flash.addFlashAttribute("refus", e.getMessage());
        }
        return "redirect:/annonces/" + id;
    }

    @GetMapping("/{id}")
    public String details(@PathVariable Long id, Model model) {
        AnnonceResponse annonce = annonces.consulterMonAnnonce(id);
        model.addAttribute("annonce", annonce);
        model.addAttribute("score", annonce.completude());
        model.addAttribute("galerie", photos.galerie(id));
        return "annonces/details";
    }

    private void chargerBiens(Model model, int page) {
        Page<BienOptionResponse> resultats = annonces.listerBiensActifs(page, 100);
        Long id = (Long) model.getAttribute("annonceId");
        model.addAttribute("galerie", id == null ? List.<Long>of() : photos.galerie(id));
        model.addAttribute("biens", resultats.getContent());
        model.addAttribute("biensPagination", resultats);
        model.addAttribute("biensPage", page);
    }
}
