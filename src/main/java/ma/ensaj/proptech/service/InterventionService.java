package ma.ensaj.proptech.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.document.RapportTechnique;
import ma.ensaj.proptech.dto.response.CorrectionResponse;
import ma.ensaj.proptech.dto.response.InterventionResponse;
import ma.ensaj.proptech.dto.response.RapportTechniqueResponse;
import ma.ensaj.proptech.dto.response.UtilisateurResponse;
import ma.ensaj.proptech.entity.CorrectionIntervention;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.entity.Intervention;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.CorrectionInterventionRepository;
import ma.ensaj.proptech.repository.jpa.IncidentRepository;
import ma.ensaj.proptech.repository.jpa.InterventionRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InterventionService {

    private final InterventionRepository interventionRepository;
    private final IncidentRepository incidentRepository;
    private final CorrectionInterventionRepository correctionRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final UtilisateurCourant utilisateurCourant;
    private final OutboxService outboxService;
    private final RapportTechniqueService rapportTechniqueService;

    public List<UtilisateurResponse> prestataires(String email) {
        utilisateurCourant.exigerRolePourEmail(email, "GESTIONNAIRE");
        List<UtilisateurResponse> liste = new ArrayList<>();
        for (Utilisateur u : utilisateurRepository.findByRole_NomAndActifTrueOrderByEmailAsc("PRESTATAIRE")) {
            liste.add(new UtilisateurResponse(u.getId(), u.getEmail(), u.isActif(), u.getRole().getNom()));
        }
        return liste;
    }

    @Transactional
    public InterventionResponse affecter(Long incidentId, Long prestataireId, String description, String email) {
        utilisateurCourant.exigerRolePourEmail(email, "GESTIONNAIRE");

        Incident incident = incidentRepository.findById(incidentId)
            .orElseThrow(() -> new ResourceNotFoundException("Incident introuvable."));
        if (Incident.CLOTURE.equals(incident.getStatut())) {
            throw BusinessException.conflict("Incident déjà clôturé.");
        }

        Utilisateur prestataire = utilisateurRepository.findById(prestataireId)
            .filter(u -> u.isActif() && "PRESTATAIRE".equals(u.getRole().getNom()))
            .orElseThrow(() -> new IllegalArgumentException("Prestataire invalide."));

        Intervention intervention = new Intervention();
        intervention.setIncident(incident);
        intervention.setPrestataire(prestataire);
        intervention.setDescription(description == null || description.isBlank() ? null : description.trim());
        intervention.setStatut(Intervention.AFFECTEE);

        incident.setStatut(Incident.EN_COURS);
        return toResponse(interventionRepository.save(intervention), null, null);
    }

    public List<InterventionResponse> mesInterventions(String email) {
        Utilisateur prestataire = utilisateurCourant.exigerRolePourEmail(email, "PRESTATAIRE");
        return toResponses(interventionRepository.findByPrestataireIdOrderByIdDesc(prestataire.getId()));
    }

    public List<InterventionResponse> interventionsProprietaire(String email) {
        Utilisateur proprietaire = utilisateurCourant.exigerRolePourEmail(email, "PROPRIETAIRE");
        return toResponses(interventionRepository.findByIncident_Bien_Proprietaire_IdOrderByIdDesc(proprietaire.getId()));
    }

    public List<InterventionResponse> toutes(String email) {
        utilisateurCourant.exigerRolePourEmail(email, "GESTIONNAIRE");
        return toResponses(interventionRepository.findAllByOrderByIdDesc());
    }

    public List<InterventionResponse> parIncident(Long incidentId, String email) {
        Utilisateur utilisateur = utilisateurCourant.exigerRolePourEmail(email, "GESTIONNAIRE", "PROPRIETAIRE");
        if (utilisateurCourant.aRole(utilisateur, "PROPRIETAIRE")) {
            Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident introuvable."));
            if (!incident.getBien().getProprietaire().getId().equals(utilisateur.getId())) {
                throw new AccessDeniedException("Accès refusé.");
            }
        }
        return toResponses(interventionRepository.findByIncidentIdOrderByIdDesc(incidentId));
    }

    public InterventionResponse detail(Long id, String email) {
        Utilisateur utilisateur = utilisateurCourant.trouverActifParEmail(email);
        Intervention intervention = trouver(id);
        verifierLecture(intervention, utilisateur);

        RapportTechnique rapport = rapportTechniqueService.dernierRapport(id).orElse(null);
        OutboxEvent outbox = outboxService.dernierEvenement(OutboxEvent.AGREGAT_INTERVENTION, id).orElse(null);
        return toResponse(intervention, rapport, outbox);
    }

    public List<RapportTechniqueResponse> historiqueRapports(Long id, String email) {
        Utilisateur utilisateur = utilisateurCourant.trouverActifParEmail(email);
        Intervention intervention = trouver(id);
        verifierLecture(intervention, utilisateur);

        List<RapportTechniqueResponse> resultats = new ArrayList<>();
        for (RapportTechnique doc : rapportTechniqueService.historiqueRapports(id)) {
            resultats.add(toRapportResponse(doc));
        }
        return resultats;
    }

    public List<CorrectionResponse> corrections(Long id, String email) {
        utilisateurCourant.exigerRolePourEmail(email, "GESTIONNAIRE");
        trouver(id);

        List<CorrectionResponse> resultats = new ArrayList<>();
        for (CorrectionIntervention c : correctionRepository.findByInterventionIdOrderByDateCorrectionDesc(id)) {
            resultats.add(new CorrectionResponse(
                c.getId(), c.getMotif(), c.getAnciennesValeurs(), c.getNouvellesValeurs(), c.getDateCorrection(), c.getAuteur().getEmail()
            ));
        }
        return resultats;
    }

    @Transactional
    public InterventionResponse avancer(
            Long id, String email, LocalDate dateDebut, LocalDate dateFin,
            String rapport, BigDecimal cout, String checklistBrut, String referencesPiecesBrut,
            Map<String, Object> detailsCategorie) {

        Utilisateur prestataire = utilisateurCourant.exigerRolePourEmail(email, "PRESTATAIRE");
        Intervention intervention = trouver(id);

        if (!intervention.getPrestataire().getId().equals(prestataire.getId())) {
            throw new AccessDeniedException("Accès refusé.");
        }
        if (Intervention.CLOTUREE.equals(intervention.getStatut())) {
            throw BusinessException.conflict("Intervention clôturée : modification directe interdite.");
        }

        if (Intervention.AFFECTEE.equals(intervention.getStatut())) {
            intervention.setDateDebut(dateDebut != null ? dateDebut : LocalDate.now());
            intervention.setStatut(Intervention.EN_COURS);
            return toResponse(intervention, null, null);
        }

        if (Intervention.EN_COURS.equals(intervention.getStatut())) {
            if (rapport == null || rapport.isBlank()) {
                throw new IllegalArgumentException("Le rapport technique est obligatoire.");
            }
            if (dateFin == null) {
                throw new IllegalArgumentException("La date de fin est obligatoire.");
            }
            if (intervention.getDateDebut() != null && dateFin.isBefore(intervention.getDateDebut())) {
                throw new IllegalArgumentException("La date de fin précède la date de début.");
            }
            verifierCout(cout);

            intervention.setDateFin(dateFin);
            intervention.setCout(cout);
            intervention.setStatut(Intervention.TERMINEE);

            outboxService.publierRapportTechnique(
                intervention,
                prestataire.getId(),
                OutboxEvent.TYPE_RAPPORT_SOUMIS,
                rapport.trim(),
                decouperTexte(checklistBrut, "\\R"),
                decouperTexte(referencesPiecesBrut, "[,\\r\\n]+"),
                detailsCategorie
            );

            OutboxEvent outbox = outboxService.dernierEvenement(OutboxEvent.AGREGAT_INTERVENTION, id).orElse(null);
            return toResponse(intervention, null, outbox);
        }

        throw BusinessException.conflict("Intervention déjà terminée, en attente de clôture.");
    }

    @Transactional
    public InterventionResponse cloturer(Long id, String email) {
        utilisateurCourant.exigerRolePourEmail(email, "GESTIONNAIRE");
        Intervention intervention = trouver(id);

        if (!Intervention.TERMINEE.equals(intervention.getStatut())) {
            throw BusinessException.conflict("Seule une intervention terminée peut être clôturée.");
        }
        verifierCout(intervention.getCout());

        intervention.setStatut(Intervention.CLOTUREE);

        Incident incident = intervention.getIncident();
        long restantes = interventionRepository.countByIncidentIdAndStatutNot(incident.getId(), Intervention.CLOTUREE);
        if (restantes == 0 && Incident.EN_COURS.equals(incident.getStatut())) {
            incident.setStatut(Incident.RESOLU);
        }
        return toResponse(intervention, null, null);
    }

    @Transactional
    public InterventionResponse corriger(
            Long id, String email, String motif, LocalDate dateDebut, LocalDate dateFin,
            String rapport, BigDecimal cout, String checklistBrut, String referencesPiecesBrut,
            Map<String, Object> detailsCategorie) {

        Utilisateur auteur = utilisateurCourant.exigerRolePourEmail(email, "GESTIONNAIRE");
        Intervention intervention = trouver(id);

        if (!Intervention.CLOTUREE.equals(intervention.getStatut())) {
            throw BusinessException.conflict("Seule une intervention clôturée peut être corrigée.");
        }
        if (motif == null || motif.isBlank() || motif.length() > 500) {
            throw new IllegalArgumentException("Motif obligatoire (500 caractères maximum).");
        }

        boolean rapportModifie = (rapport != null && !rapport.isBlank())
            || (checklistBrut != null && !checklistBrut.isBlank())
            || (referencesPiecesBrut != null && !referencesPiecesBrut.isBlank())
            || (detailsCategorie != null && !detailsCategorie.isEmpty());

        if (dateDebut == null && dateFin == null && !rapportModifie && cout == null) {
            throw new IllegalArgumentException("Aucune valeur à corriger.");
        }
        if (cout != null) {
            verifierCout(cout);
        }

        Optional<RapportTechnique> precedent = rapportModifie ? rapportTechniqueService.dernierRapport(id) : Optional.empty();
        String anciennes = formaterResume(intervention, precedent.map(RapportTechnique::getObservations).orElse(null));

        if (dateDebut != null) intervention.setDateDebut(dateDebut);
        if (dateFin != null) intervention.setDateFin(dateFin);
        if (cout != null) intervention.setCout(cout);

        if (intervention.getDateDebut() != null && intervention.getDateFin() != null
                && intervention.getDateFin().isBefore(intervention.getDateDebut())) {
            throw new IllegalArgumentException("La date de fin précède la date de début.");
        }

        String infoNouveauRapport = null;
        if (rapportModifie) {
            String observations = (rapport != null && !rapport.isBlank())
                ? rapport.trim()
                : precedent.map(RapportTechnique::getObservations).orElse(null);
            if (observations == null || observations.isBlank()) {
                throw new IllegalArgumentException("Les observations du rapport sont obligatoires.");
            }
            List<String> checklist = (checklistBrut != null && !checklistBrut.isBlank())
                ? decouperTexte(checklistBrut, "\\R")
                : precedent.map(RapportTechnique::getChecklist).orElse(List.of());
            List<String> pieces = (referencesPiecesBrut != null && !referencesPiecesBrut.isBlank())
                ? decouperTexte(referencesPiecesBrut, "[,\\r\\n]+")
                : precedent.map(RapportTechnique::getReferencesPieces).orElse(List.of());

            int nouvelleVersion = outboxService.publierRapportTechnique(
                intervention, auteur.getId(), OutboxEvent.TYPE_RAPPORT_CORRIGE,
                observations, checklist, pieces, detailsCategorie
            );
            infoNouveauRapport = "v" + nouvelleVersion + ": " + observations;
        }

        CorrectionIntervention correction = new CorrectionIntervention();
        correction.setIntervention(intervention);
        correction.setAuteur(auteur);
        correction.setMotif(motif.trim());
        correction.setAnciennesValeurs(anciennes);
        correction.setNouvellesValeurs(formaterResume(intervention, infoNouveauRapport));
        correction.setDateCorrection(LocalDateTime.now(ZoneOffset.UTC));
        correctionRepository.save(correction);

        OutboxEvent outbox = outboxService.dernierEvenement(OutboxEvent.AGREGAT_INTERVENTION, id).orElse(null);
        return toResponse(intervention, precedent.orElse(null), outbox);
    }

    @Transactional
    public void relancerSynchronisationRapport(Long id, String email) {
        utilisateurCourant.exigerRolePourEmail(email, "GESTIONNAIRE");
        trouver(id);
        outboxService.relancer(OutboxEvent.AGREGAT_INTERVENTION, id);
    }

    private List<InterventionResponse> toResponses(List<Intervention> liste) {
        List<InterventionResponse> resultats = new ArrayList<>();
        for (Intervention i : liste) {
            resultats.add(toResponse(i, null, null));
        }
        return resultats;
    }

    private InterventionResponse toResponse(Intervention intervention, RapportTechnique rapport, OutboxEvent outbox) {
        RapportTechniqueResponse rapportDto = toRapportResponse(rapport);
        return new InterventionResponse(
            intervention.getId(),
            intervention.getDescription(),
            rapportDto != null ? rapportDto.observations() : null,
            intervention.getDateDebut(),
            intervention.getDateFin(),
            intervention.getCout(),
            intervention.getStatut(),
            intervention.getIncident().getId(),
            intervention.getPrestataire().getEmail(),
            rapportDto,
            outbox != null ? outbox.getStatut().name() : "AUCUN",
            outbox != null ? outbox.getTentatives() : 0,
            outbox != null ? outbox.getDerniereErreur() : null,
            outbox != null ? outbox.getId() : null
        );
    }

    private RapportTechniqueResponse toRapportResponse(RapportTechnique doc) {
        if (doc == null) {
            return null;
        }
        return new RapportTechniqueResponse(
            doc.getVersion(), doc.getCategorie(), doc.getObservations(),
            doc.getChecklist(), doc.getReferencesPieces(), doc.getDetailsCategorie(), doc.getUpdatedAt()
        );
    }

    private Intervention trouver(Long id) {
        return interventionRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Intervention introuvable."));
    }

    private void verifierLecture(Intervention intervention, Utilisateur utilisateur) {
        boolean autorise = utilisateurCourant.aRole(utilisateur, "GESTIONNAIRE")
            || (utilisateurCourant.aRole(utilisateur, "PROPRIETAIRE")
                && intervention.getIncident().getBien().getProprietaire().getId().equals(utilisateur.getId()))
            || (utilisateurCourant.aRole(utilisateur, "PRESTATAIRE")
                && intervention.getPrestataire().getId().equals(utilisateur.getId()));
        if (!autorise) {
            throw new AccessDeniedException("Accès refusé.");
        }
    }

    private void verifierCout(BigDecimal cout) {
        if (cout == null || cout.signum() < 0) {
            throw new IllegalArgumentException("Le coût est obligatoire et doit être positif ou nul.");
        }
    }

    private String formaterResume(Intervention i, String infoRapport) {
        String base = "dateDebut=" + i.getDateDebut() + "; dateFin=" + i.getDateFin() + "; cout=" + i.getCout();
        return infoRapport != null ? base + "; rapport=" + infoRapport : base;
    }

    private List<String> decouperTexte(String brut, String regex) {
        if (brut == null || brut.isBlank()) {
            return List.of();
        }
        List<String> elements = new ArrayList<>();
        for (String part : brut.split(regex)) {
            String nettoye = part.trim();
            if (!nettoye.isEmpty()) {
                elements.add(nettoye);
            }
        }
        return elements;
    }
}
