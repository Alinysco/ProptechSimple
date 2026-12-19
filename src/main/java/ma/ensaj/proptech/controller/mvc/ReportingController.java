package ma.ensaj.proptech.controller.mvc;

import java.security.Principal;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.service.ReportingService;

@Controller
@RequestMapping("/reporting")
@RequiredArgsConstructor
public class ReportingController {

    private final ReportingService reportingService;

    @GetMapping
    @PreAuthorize("hasAnyRole('PROPRIETAIRE','GESTIONNAIRE')")
    public String tableauDeBord(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate debut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin,
            Principal principal,
            Model model) {

        if (debut != null && fin != null && debut.isAfter(fin)) {
            model.addAttribute("erreur", "La date de début doit précéder la date de fin.");
            debut = null;
            fin = null;
        }

        model.addAttribute("ind", reportingService.indicateurs(principal.getName(), debut, fin));
        return "reporting/dashboard";
    }
}
