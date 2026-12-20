package ma.ensaj.proptech.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.BienOptionResponse;
import ma.ensaj.proptech.dto.response.IncidentResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.ContratRepository;
import ma.ensaj.proptech.repository.jpa.IncidentRepository;
import ma.ensaj.proptech.repository.jpa.InterventionRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class IncidentService {

    private final IncidentRepository incidentRepository;
    private final BienRepository bienRepository;
    private final ContratRepository contratRepository;
    private final InterventionRepository interventionRepository;
    private final UtilisateurCourant utilisateurCourant;

    @Transactional
    public IncidentResponse signaler(String email, Long bienId, String description, String categorie, String priorite) {
        Utilisateur locataire = utilisateurCourant.exigerRolePourEmail(email, "LOCATAIRE");

        if (bienId == null) {
            throw new IllegalArgumentException("Le bien est obligatoire.");
        }
        if (description == null || description.isBlank() || description.length() > 2000) {
            throw new IllegalArgumentException("Description obligatoire (2000 caractères maximum).");
        }

        Bien bien = bienRepository.findById(bienId)
            .filter(Bien::isActif)
            .orElseThrow(() -> new IllegalArgumentException("Bien introuvable ou archivé."));

        if (!contratRepository.existsByLocataire_IdAndBien_IdAndStatut(locataire.getId(), bienId, StatutContrat.ACTIF)) {
            throw new IllegalArgumentException("Aucun contrat actif pour ce bien.");
        }

        Incident incident = new Incident();
        incident.setDescription(description.trim());
        incident.setCategorie(validerValeur(categorie, Incident.CATEGORIES, "Catégorie invalide."));
        incident.setPriorite(validerValeur(priorite, Incident.PRIORITES, "Priorité invalide."));
        incident.setStatut(Incident.OUVERT);
        incident.setDateSignalement(LocalDateTime.now());
        incident.setBien(bien);
        incident.setLocataire(locataire);

        return toResponse(incidentRepository.save(incident));
    }

    public List<BienOptionResponse> biensSignalables(String email) {
        Utilisateur locataire = utilisateurCourant.exigerRolePourEmail(email, "LOCATAIRE");
        List<BienOptionResponse> options = new ArrayList<>();
        for (Bien b : contratRepository.biensDuLocataire(locataire.getId(), StatutContrat.ACTIF)) {
            options.add(new BienOptionResponse(b.getId(), b.getReference(), b.getAdresse()));
        }
        return options;
    }

    public List<IncidentResponse> mesIncidents(String email) {
        Utilisateur locataire = utilisateurCourant.exigerRolePourEmail(email, "LOCATAIRE");
        List<IncidentResponse> resultats = new ArrayList<>();
        for (Incident i : incidentRepository.findByLocataireIdOrderByDateSignalementDesc(locataire.getId())) {
            resultats.add(toResponse(i));
        }
        return resultats;
    }

    public List<IncidentResponse> incidentsProprietaire(String email) {
        Utilisateur proprietaire = utilisateurCourant.exigerRolePourEmail(email, "PROPRIETAIRE");
        List<IncidentResponse> resultats = new ArrayList<>();
        for (Incident i : incidentRepository.findByBien_Proprietaire_IdOrderByDateSignalementDesc(proprietaire.getId())) {
            resultats.add(toResponse(i));
        }
        return resultats;
    }

    public List<IncidentResponse> tous(String email) {
        utilisateurCourant.exigerRolePourEmail(email, "GESTIONNAIRE");
        List<IncidentResponse> resultats = new ArrayList<>();
        for (Incident i : incidentRepository.findAllByOrderByDateSignalementDesc()) {
            resultats.add(toResponse(i));
        }
        return resultats;
    }

    public IncidentResponse detail(Long id, String email) {
        Utilisateur utilisateur = utilisateurCourant.trouverActifParEmail(email);
        Incident incident = trouver(id);

        boolean autorise = utilisateurCourant.aRole(utilisateur, "GESTIONNAIRE")
            || (utilisateurCourant.aRole(utilisateur, "PROPRIETAIRE")
                && incident.getBien().getProprietaire().getId().equals(utilisateur.getId()))
            || (utilisateurCourant.aRole(utilisateur, "LOCATAIRE") && incident.getLocataire().getId().equals(utilisateur.getId()))
            || (utilisateurCourant.aRole(utilisateur, "PRESTATAIRE")
                && interventionRepository.existsByIncidentIdAndPrestataireId(id, utilisateur.getId()));

        if (!autorise) {
            throw new AccessDeniedException("Accès refusé.");
        }
        return toResponse(incident);
    }

    @Transactional
    public IncidentResponse classer(Long id, String email, String categorie, String priorite) {
        utilisateurCourant.exigerRolePourEmail(email, "GESTIONNAIRE");
        Incident incident = trouver(id);

        if (Incident.CLOTURE.equals(incident.getStatut())) {
            throw BusinessException.conflict("Incident déjà clôturé.");
        }
        incident.setCategorie(validerValeur(categorie, Incident.CATEGORIES, "Catégorie invalide."));
        incident.setPriorite(validerValeur(priorite, Incident.PRIORITES, "Priorité invalide."));
        return toResponse(incident);
    }

    @Transactional
    public IncidentResponse cloturer(Long id, String email) {
        utilisateurCourant.exigerRolePourEmail(email, "GESTIONNAIRE");
        Incident incident = trouver(id);

        if (!Incident.RESOLU.equals(incident.getStatut())) {
            throw BusinessException.conflict("Seul un incident résolu peut être clôturé.");
        }
        incident.setStatut(Incident.CLOTURE);
        return toResponse(incident);
    }

    private IncidentResponse toResponse(Incident incident) {
        return new IncidentResponse(
            incident.getId(),
            incident.getDescription(),
            incident.getCategorie(),
            incident.getPriorite(),
            incident.getStatut(),
            incident.getDateSignalement(),
            incident.getBien().getId(),
            incident.getBien().getReference(),
            incident.getLocataire().getEmail(),
            incident.getBien().getType()
        );
    }

    private Incident trouver(Long id) {
        return incidentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Incident introuvable."));
    }

    private String validerValeur(String valeur, Set<String> autorisees, String message) {
        String normalisee = valeur == null ? "" : valeur.trim().toUpperCase(Locale.ROOT);
        if (!autorisees.contains(normalisee)) {
            throw new IllegalArgumentException(message);
        }
        return normalisee;
    }
}
