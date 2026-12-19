package ma.ensaj.proptech.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.BienCreateRequest;
import ma.ensaj.proptech.dto.request.BienUpdateRequest;
import ma.ensaj.proptech.dto.response.BienResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.entity.Intervention;
import ma.ensaj.proptech.entity.StatutAnnonce;
import ma.ensaj.proptech.entity.StatutCandidature;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutVisite;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.AnnonceRepository;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.CandidatureRepository;
import ma.ensaj.proptech.repository.jpa.ContratRepository;
import ma.ensaj.proptech.repository.jpa.IncidentRepository;
import ma.ensaj.proptech.repository.jpa.InterventionRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.repository.jpa.VisiteRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

/**
 * Service métier F1 — Gestion des biens immobiliers (création, consultation, modification, archivage).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BienService {

    private final BienRepository bienRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final UtilisateurCourant utilisateurCourant;
    private final AnnonceRepository annonceRepository;
    private final VisiteRepository visiteRepository;
    private final CandidatureRepository candidatureRepository;
    private final ContratRepository contratRepository;
    private final IncidentRepository incidentRepository;
    private final InterventionRepository interventionRepository;

    @Transactional
    public BienResponse create(BienCreateRequest request) {
        utilisateurCourant.verifierGestionnaire();

        if (bienRepository.existsByReference(request.reference())) {
            throw BusinessException.conflict("Cette référence existe déjà.");
        }

        Utilisateur proprietaire = utilisateurRepository.findById(request.proprietaireId())
            .orElseThrow(() -> new ResourceNotFoundException("Propriétaire introuvable."));

        if (!proprietaire.isActif()) {
            throw BusinessException.conflict("Le propriétaire est désactivé.");
        }
        if (!"PROPRIETAIRE".equals(proprietaire.getRole().getNom())) {
            throw BusinessException.conflict("Cet utilisateur n'est pas un propriétaire.");
        }

        Bien bien = new Bien();
        bien.setReference(request.reference());
        bien.setAdresse(request.adresse());
        bien.setVille(request.ville());
        bien.setType(request.type());
        bien.setSurface(request.surface());
        bien.setProprietaire(proprietaire);
        bien.setActif(true);

        return toResponse(bienRepository.save(bien));
    }

    public BienResponse findById(Long id) {
        Bien bien = getBienOrThrow(id);
        utilisateurCourant.verifierConsultationBien(bien);
        return toResponse(bien);
    }

    public Page<BienResponse> findAll(Pageable pageable) {
        utilisateurCourant.verifierGestionnaire();
        return bienRepository.findByActifTrue(pageable).map(this::toResponse);
    }

    public Page<BienResponse> findByProprietaire(Long proprietaireId, Pageable pageable) {
        utilisateurCourant.verifierConsultationProprietaire(proprietaireId);
        return bienRepository.findByProprietaire_IdAndActifTrue(proprietaireId, pageable).map(this::toResponse);
    }

    @Transactional
    public BienResponse update(Long id, BienUpdateRequest request) {
        utilisateurCourant.verifierGestionnaire();

        Bien bien = getBienForUpdateOrThrow(id);
        if (!bien.isActif()) {
            throw BusinessException.conflict("Impossible de modifier un bien archivé.");
        }

        bien.setAdresse(request.adresse());
        bien.setVille(request.ville());
        bien.setType(request.type());
        bien.setSurface(request.surface());

        return toResponse(bien);
    }

    /**
     * Archivage logique d'un bien (actif = false) après vérification directe qu'aucune
     * opération métier active (annonce, visite, candidature, contrat, incident, intervention) n'est en cours.
     */
    @Transactional
    public void archiver(Long id) {
        utilisateurCourant.verifierGestionnaire();

        Bien bien = getBienForUpdateOrThrow(id);
        if (!bien.isActif()) {
            return;
        }

        List<String> blocages = new ArrayList<>();
        if (annonceRepository.existsByBien_IdAndStatut(id, StatutAnnonce.PUBLIEE)) {
            blocages.add("une annonce est encore publiée");
        }
        if (visiteRepository.existsByAnnonce_Bien_IdAndStatutIn(id, List.of(StatutVisite.DEMANDEE, StatutVisite.CONFIRMEE))) {
            blocages.add("une visite est encore en cours");
        }
        if (candidatureRepository.existsByAnnonce_Bien_IdAndStatutIn(id, List.of(StatutCandidature.SOUMISE, StatutCandidature.EN_ETUDE))) {
            blocages.add("une candidature est encore à l'étude");
        }
        if (contratRepository.existsByBien_IdAndStatutIn(id, List.of(StatutContrat.SIGNE, StatutContrat.ACTIF))) {
            blocages.add("un contrat est signé ou actif");
        }
        if (incidentRepository.existsByBien_IdAndStatutNot(id, Incident.CLOTURE)) {
            blocages.add("un incident n'est pas clôturé");
        }
        if (interventionRepository.existsByIncident_Bien_IdAndStatutNotIn(id, List.of(Intervention.TERMINEE, Intervention.CLOTUREE))) {
            blocages.add("une intervention n'est pas terminée");
        }

        if (!blocages.isEmpty()) {
            throw BusinessException.conflict("Archivage impossible : " + String.join(", ", blocages) + ".");
        }

        bien.setActif(false);
    }

    public static BienResponse toBienResponse(Bien bien) {
        return new BienResponse(
            bien.getId(),
            bien.getReference(),
            bien.getAdresse(),
            bien.getVille(),
            bien.getType(),
            bien.getSurface(),
            bien.getProprietaire().getId(),
            bien.isActif()
        );
    }

    private BienResponse toResponse(Bien bien) {
        return toBienResponse(bien);
    }

    private Bien getBienOrThrow(Long id) {
        return bienRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Bien introuvable : " + id));
    }

    private Bien getBienForUpdateOrThrow(Long id) {
        return bienRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new ResourceNotFoundException("Bien introuvable : " + id));
    }
}
