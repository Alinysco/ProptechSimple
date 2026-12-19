package ma.ensaj.proptech.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.DecisionCandidature;
import ma.ensaj.proptech.dto.request.DepotCandidature;
import ma.ensaj.proptech.dto.response.DossierResponse;
import ma.ensaj.proptech.entity.Annonce;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Candidature;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutAnnonce;
import ma.ensaj.proptech.entity.StatutCandidature;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.AffectationAgentBienRepository;
import ma.ensaj.proptech.repository.jpa.AnnonceRepository;
import ma.ensaj.proptech.repository.jpa.CandidatureRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CandidatureService {

    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final CandidatureRepository candidatureRepository;
    private final AnnonceRepository annonceRepository;
    private final AffectationAgentBienRepository affectationRepository;
    private final UtilisateurCourant utilisateurCourant;
    private final OutboxService outboxService;

    public Page<DossierResponse> consulter(int page, int taille) {
        Utilisateur u = utilisateurCourant.exigerParticipantVisites();
        Pageable pagination = AnnonceService.creerPage(page, taille, Sort.by(Sort.Direction.DESC, "dateDepot", "id"));

        Page<Candidature> dossiers;
        if ("AGENT".equals(u.getRole().getNom())) {
            dossiers = candidatureRepository.dossiersAgent(u.getId(), pagination);
        } else {
            dossiers = candidatureRepository.findByCandidat_Id(u.getId(), pagination);
        }
        return dossiers.map(DossierResponse::depuis);
    }

    public DossierResponse detail(Long id) {
        return DossierResponse.depuis(chargerEtAutoriser(id, false));
    }

    Candidature chargerEtAutoriser(Long id, boolean verrouiller) {
        Utilisateur u = utilisateurCourant.exigerParticipantVisites();
        Candidature candidature = (verrouiller ? candidatureRepository.verrouiller(id) : candidatureRepository.findById(id))
            .orElseThrow(this::introuvable);

        if ("CANDIDAT".equals(u.getRole().getNom())) {
            if (!u.getId().equals(candidature.getCandidat().getId())) {
                throw introuvable();
            }
        } else {
            boolean estSonAgent = u.getId().equals(candidature.getAnnonce().getAgent().getId());
            boolean affecte = affectationRepository.existsByBien_IdAndAgent_IdAndActifTrue(
                candidature.getAnnonce().getBien().getId(), u.getId()
            );
            if (!estSonAgent || !affecte) {
                throw introuvable();
            }
        }
        return candidature;
    }

    @Transactional
    public DossierResponse deposer(DepotCandidature demande) {
        Utilisateur candidat = utilisateurCourant.exigerCandidat();
        Annonce annonce = annonceRepository.verrouillerParId(demande.annonceId()).orElseThrow(this::introuvable);
        Bien bien = annonceRepository.verrouillerBien(annonce.getBien().getId()).orElseThrow(this::introuvable);
        utilisateurCourant.verifierAgent(annonce.getAgent());

        boolean offreValide = annonce.getStatut() == StatutAnnonce.PUBLIEE
            && bien.isActif()
            && annonceRepository.compterIndisponibilites(bien.getId(), annonce.getDateDisponibilite()) == 0
            && affectationRepository.existsByBien_IdAndAgent_IdAndActifTrue(bien.getId(), annonce.getAgent().getId());

        if (!offreValide) {
            throw BusinessException.conflict("Cette annonce ne reçoit plus de candidatures.");
        }
        if (candidatureRepository.existsByAnnonce_IdAndCandidat_Id(annonce.getId(), candidat.getId())) {
            throw BusinessException.conflict("Un dossier existe déjà pour cette annonce et ce candidat.");
        }

        Candidature candidature = new Candidature();
        candidature.setCandidat(candidat);
        candidature.setAnnonce(annonce);
        candidature.setDateDepot(LocalDateTime.now());
        ajouterNoteHistorique(candidature, demande.commentaire());

        candidatureRepository.save(candidature);
        outboxService.publierTransitionF3(OutboxEvent.AGREGAT_CANDIDATURE, candidature.getId(), annonce.getId(), null, candidature.getStatut());
        return DossierResponse.depuis(candidature);
    }

    @Transactional
    public DossierResponse decider(Long id, DecisionCandidature decision) {
        utilisateurCourant.exigerAgent();
        Candidature candidature = chargerEtAutoriser(id, true);

        StatutCandidature avant = candidature.getStatut();
        StatutCandidature apres = decision.statut();

        boolean transitionValide = (avant == StatutCandidature.SOUMISE && apres == StatutCandidature.EN_ETUDE)
            || (avant == StatutCandidature.EN_ETUDE && (apres == StatutCandidature.ACCEPTEE || apres == StatutCandidature.REFUSEE));

        if (!transitionValide) {
            throw BusinessException.conflict("Cette transition de dossier est impossible.");
        }

        candidature.setStatut(apres);
        ajouterNoteHistorique(candidature, decision.commentaire());

        outboxService.publierTransitionF3(OutboxEvent.AGREGAT_CANDIDATURE, id, candidature.getAnnonce().getId(), avant, apres);
        return DossierResponse.depuis(candidature);
    }

    private void ajouterNoteHistorique(Candidature c, String commentaire) {
        if (commentaire != null && commentaire.length() > 2000) {
            throw new IllegalArgumentException("Commentaire trop long (maximum 2000 caractères).");
        }
        String ligne = LocalDateTime.now().format(FORMAT_DATE) + " · " + c.getStatut();
        if (commentaire != null && !commentaire.isBlank()) {
            ligne = ligne + " — " + commentaire.strip();
        }
        c.setCommentaire(c.getCommentaire() == null ? ligne : c.getCommentaire() + "\n" + ligne);
    }

    private ResourceNotFoundException introuvable() {
        return new ResourceNotFoundException("Dossier ou annonce introuvable.");
    }
}
