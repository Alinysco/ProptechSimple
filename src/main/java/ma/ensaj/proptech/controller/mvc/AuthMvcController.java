package ma.ensaj.proptech.controller.mvc;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.RegisterRequest;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.service.UtilisateurService;

@Controller
@RequiredArgsConstructor
public class AuthMvcController {

    private final UtilisateurService utilisateurService;

    @GetMapping("/login")
    public String login() {
        return "auth/login";
    }

    @GetMapping("/register")
    public String registerForm(Model model) {
        model.addAttribute("form", new RegisterRequest("", ""));
        return "auth/register";
    }

    @PostMapping("/register")
    public String register(
            @Valid @ModelAttribute("form") RegisterRequest form,
            BindingResult errors,
            HttpServletResponse response,
            RedirectAttributes flash) {
        if (!errors.hasErrors()) {
            try {
                utilisateurService.register(form);
                flash.addFlashAttribute("succes", "Compte créé. Vous pouvez maintenant vous connecter.");
                return "redirect:/login";
            } catch (BusinessException ex) {
                errors.rejectValue("email", "duplicate", ex.getMessage());
            } catch (IllegalArgumentException ex) {
                errors.rejectValue("password", "password", ex.getMessage());
            }
        }
        response.setStatus(400);
        return "auth/register";
    }

    @GetMapping("/access-denied")
    public String accesRefuse(HttpServletResponse response, Model model) {
        response.setStatus(403);
        model.addAttribute("code", 403);
        model.addAttribute("message", "Vous ne disposez pas des autorisations nécessaires.");
        return "error/status";
    }
}
