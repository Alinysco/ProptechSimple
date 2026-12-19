package ma.ensaj.proptech.controller.mvc;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.service.PatrimoineLectureService;

@Controller
@RequiredArgsConstructor
public class DashboardMvcController {

    private final PatrimoineLectureService lecture;

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        if (authentication != null) {
            for (GrantedAuthority authority : authentication.getAuthorities()) {
                if ("ROLE_AGENT".equals(authority.getAuthority())) {
                    return "redirect:/espace-agent/dashboard";
                }
            }
        }
        model.addAttribute("statistiques", lecture.statistiques());
        return "dashboard/index";
    }
}
