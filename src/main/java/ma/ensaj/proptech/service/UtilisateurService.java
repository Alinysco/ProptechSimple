package ma.ensaj.proptech.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.RegisterRequest;
import ma.ensaj.proptech.dto.response.UtilisateurResponse;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.RoleRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UtilisateurService {

    private final UtilisateurRepository utilisateurRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public UtilisateurResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);

        if (utilisateurRepository.existsByEmail(email)) {
            throw BusinessException.conflict("Cette adresse email existe déjà.");
        }
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Mot de passe trop long pour BCrypt.");
        }

        // Toute inscription publique crée uniquement un compte CANDIDAT (règle V3).
        Role role = roleRepository.findByNom("CANDIDAT")
            .orElseThrow(() -> new ResourceNotFoundException("Rôle CANDIDAT introuvable."));

        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setEmail(email);
        utilisateur.setPasswordHash(passwordEncoder.encode(request.password()));
        utilisateur.setActif(true);
        utilisateur.setRole(role);

        return toResponse(utilisateurRepository.save(utilisateur));
    }

    public UtilisateurResponse findById(Long id) {
        Utilisateur utilisateur = utilisateurRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable."));
        return toResponse(utilisateur);
    }

    public UtilisateurResponse findByEmail(String email) {
        Utilisateur utilisateur = utilisateurRepository.findByEmail(email.trim().toLowerCase(Locale.ROOT))
            .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable."));
        return toResponse(utilisateur);
    }

    public List<UtilisateurResponse> findAll() {
        List<UtilisateurResponse> resultats = new ArrayList<>();
        for (Utilisateur u : utilisateurRepository.findAll()) {
            resultats.add(toResponse(u));
        }
        return resultats;
    }

    private UtilisateurResponse toResponse(Utilisateur u) {
        return new UtilisateurResponse(u.getId(), u.getEmail(), u.isActif(), u.getRole().getNom());
    }
}
