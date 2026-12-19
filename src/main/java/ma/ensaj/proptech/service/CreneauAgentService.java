package ma.ensaj.proptech.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.CreneauAgentFormulaire;
import ma.ensaj.proptech.dto.response.CreneauAgentResponse;
import ma.ensaj.proptech.entity.CreneauAgent;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.repository.jpa.CreneauAgentRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CreneauAgentService {

    private final CreneauAgentRepository creneauRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final UtilisateurCourant utilisateurCourant;

    @Transactional
    public CreneauAgentResponse creer(CreneauAgentFormulaire formulaire) {
        Utilisateur connecte = utilisateurCourant.exigerAgent();

        // Verrouiller l'agent pour empêcher la création simultanée de deux créneaux qui se chevauchent.
        Utilisateur agent = utilisateurRepository.findByIdForUpdate(connecte.getId())
            .orElseThrow(() -> new AccessDeniedException("Compte introuvable."));
        utilisateurCourant.verifierAgent(agent);

        if (formulaire == null || formulaire.getDebut() == null || formulaire.getFin() == null) {
            throw new IllegalArgumentException("Les dates de début et de fin sont obligatoires.");
        }
        if (!formulaire.getDebut().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Le créneau doit commencer dans le futur.");
        }
        if (!formulaire.getFin().isAfter(formulaire.getDebut())) {
            throw new IllegalArgumentException("La date de fin doit être postérieure à la date de début.");
        }

        boolean chevauche = creneauRepository.existsByAgent_IdAndDebutLessThanAndFinGreaterThan(
            agent.getId(), formulaire.getFin(), formulaire.getDebut()
        );
        if (chevauche) {
            throw BusinessException.conflict("Ce créneau chevauche un créneau existant.");
        }

        CreneauAgent creneau = new CreneauAgent();
        creneau.setDebut(formulaire.getDebut());
        creneau.setFin(formulaire.getFin());
        creneau.setAgent(agent);

        return toResponse(creneauRepository.save(creneau));
    }

    public List<CreneauAgentResponse> consulterPeriode(LocalDateTime debut, LocalDateTime fin) {
        Utilisateur agent = utilisateurCourant.exigerAgent();
        if (debut == null || fin == null || !debut.isBefore(fin)) {
            throw new IllegalArgumentException("Le début de la période doit précéder la fin.");
        }

        List<CreneauAgentResponse> resultats = new ArrayList<>();
        for (CreneauAgent c : creneauRepository.chercherSurPeriode(agent.getId(), debut, fin)) {
            resultats.add(toResponse(c));
        }
        return resultats;
    }

    public Page<CreneauAgentResponse> consulter(int page, int taille) {
        Utilisateur agent = utilisateurCourant.exigerAgent();
        return creneauRepository
            .findByAgent_IdOrderByDebutAscIdAsc(agent.getId(), AnnonceService.creerPage(page, taille, Sort.unsorted()))
            .map(this::toResponse);
    }

    private CreneauAgentResponse toResponse(CreneauAgent creneau) {
        return new CreneauAgentResponse(creneau.getId(), creneau.getDebut(), creneau.getFin());
    }
}
