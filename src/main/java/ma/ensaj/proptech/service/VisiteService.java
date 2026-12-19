package ma.ensaj.proptech.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.DemandeVisite;
import ma.ensaj.proptech.dto.response.PlageVisite;
import ma.ensaj.proptech.dto.response.VisiteResponse;
import ma.ensaj.proptech.entity.Annonce;
import ma.ensaj.proptech.entity.CreneauAgent;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutAnnonce;
import ma.ensaj.proptech.entity.StatutVisite;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.entity.Visite;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.AffectationAgentBienRepository;
import ma.ensaj.proptech.repository.jpa.AnnonceRepository;
import ma.ensaj.proptech.repository.jpa.CreneauAgentRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.repository.jpa.VisiteRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

/**
 * Service métier F3 — Gestion des visites et règle de concurrence C2
 * (verrouillage dans un ordre constant : Annonce -> Bien -> Agent).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VisiteService {

    private final VisiteRepository visiteRepository;
    private final UtilisateurCourant utilisateurCourant;
    private final AnnonceRepository annonceRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final AffectationAgentBienRepository affectationRepository;
    private final CreneauAgentRepository creneauRepository;
    private final OutboxService outboxService;

    public Page<VisiteResponse> consulter(int page, int taille) {
        Utilisateur utilisateur = utilisateurCourant.exigerParticipantVisites();
        Pageable pagination = AnnonceService.creerPage(page, taille, Sort.by("debut", "id"));

        Page<Visite> liste;
        if ("AGENT".equals(utilisateur.getRole().getNom())) {
            liste = visiteRepository.trouverPourAgent(utilisateur.getId(), pagination);
        } else {
            liste = visiteRepository.findByCandidat_Id(utilisateur.getId(), pagination);
        }
        return liste.map(VisiteResponse::depuis);
    }

    public VisiteResponse detail(Long id) {
        Utilisateur u = utilisateurCourant.exigerParticipantVisites();
        Visite visite = visiteRepository.findById(id).orElseThrow(this::introuvable);

        if ("AGENT".equals(u.getRole().getNom())) {
            boolean estSonAgent = u.getId().equals(visite.getAgent().getId());
            boolean affecte = affectationRepository.existsByBien_IdAndAgent_IdAndActifTrue(
                visite.getAnnonce().getBien().getId(), u.getId()
            );
            if (!estSonAgent || !affecte) {
                throw introuvable();
            }
        } else if (!u.getId().equals(visite.getCandidat().getId())) {
            throw introuvable();
        }

        return VisiteResponse.depuis(visite);
    }

    public List<VisiteResponse> calendrier(LocalDateTime debut, LocalDateTime fin) {
        Long agentId = utilisateurCourant.exigerAgent().getId();
        List<VisiteResponse> resultats = new ArrayList<>();
        for (Visite v : visiteRepository.semaineAgent(agentId, debut, fin)) {
            resultats.add(VisiteResponse.depuis(v));
        }
        return resultats;
    }

    /** Calcule les plages horaires libres sur une journée en soustrayant les visites déjà confirmées. */
    public List<PlageVisite> disponibilites(Long annonceId, LocalDate jour) {
        utilisateurCourant.exigerCandidat();
        Annonce annonce = annonceRepository.findById(annonceId).orElseThrow(this::introuvable);
        verifierOffreActive(annonce);

        LocalDateTime debut = jour.atStartOfDay();
        LocalDateTime fin = debut.plusDays(1);
        LocalDateTime maintenant = LocalDateTime.now();
        if (debut.isBefore(maintenant)) {
            debut = maintenant.withSecond(0).withNano(0).plusMinutes(1);
        }

        Long bienId = annonce.getBien().getId();
        Long agentId = annonce.getAgent().getId();
        if (!debut.isBefore(fin) || visiteRepository.compterIndisponibilites(bienId, jour, jour) > 0) {
            return List.of();
        }

        List<Visite> occupees = visiteRepository.confirmations(agentId, bienId, debut, fin);
        List<PlageVisite> libres = new ArrayList<>();

        for (CreneauAgent creneau : creneauRepository.chercherSurPeriode(agentId, debut, fin)) {
            LocalDateTime curseur = creneau.getDebut().isAfter(debut) ? creneau.getDebut() : debut;
            LocalDateTime limite = creneau.getFin().isBefore(fin) ? creneau.getFin() : fin;

            for (Visite visite : occupees) {
                if (!visite.getDebut().isBefore(limite)) {
                    break;
                }
                if (!visite.getFin().isAfter(curseur)) {
                    continue;
                }
                if (curseur.isBefore(visite.getDebut())) {
                    libres.add(new PlageVisite(curseur, visite.getDebut()));
                }
                curseur = visite.getFin();
            }
            if (curseur.isBefore(limite)) {
                libres.add(new PlageVisite(curseur, limite));
            }
        }
        return libres;
    }

    @Transactional
    public VisiteResponse demander(DemandeVisite demande) {
        Utilisateur candidat = utilisateurCourant.exigerCandidat();
        Annonce annonce = annonceRepository.verrouillerParId(demande.annonceId()).orElseThrow(this::introuvable);
        verrouillerBienEtAgent(annonce);
        verifierOffreActive(annonce);
        verifierPeriodeDisponible(annonce, demande.debut(), demande.fin());

        Visite visite = new Visite();
        visite.setAnnonce(annonce);
        visite.setCandidat(candidat);
        visite.setAgent(annonce.getAgent());
        visite.setDebut(demande.debut());
        visite.setFin(demande.fin());
        visiteRepository.save(visite);

        outboxService.publierTransitionF3(OutboxEvent.AGREGAT_VISITE, visite.getId(), annonce.getId(), null, visite.getStatut());
        return VisiteResponse.depuis(visite);
    }

    @Transactional
    public VisiteResponse traiter(Long id, StatutVisite cible, String resultat) {
        Utilisateur u = utilisateurCourant.exigerParticipantVisites();
        Visite visite = visiteRepository.verrouiller(id).orElseThrow(this::introuvable);

        boolean estAgent = "AGENT".equals(u.getRole().getNom());
        if (estAgent && !u.getId().equals(visite.getAgent().getId())) {
            throw introuvable();
        }
        if (!estAgent && !u.getId().equals(visite.getCandidat().getId())) {
            throw introuvable();
        }
        if (!estAgent && cible != StatutVisite.ANNULEE) {
            throw new AccessDeniedException("Action réservée à l'agent.");
        }

        Annonce annonce = annonceRepository.verrouillerParId(visite.getAnnonce().getId()).orElseThrow(this::introuvable);
        verrouillerBienEtAgent(annonce);

        if (estAgent && !affectationRepository.existsByBien_IdAndAgent_IdAndActifTrue(annonce.getBien().getId(), u.getId())) {
            throw introuvable();
        }

        StatutVisite avant = visite.getStatut();
        LocalDateTime maintenant = LocalDateTime.now();

        if (cible == StatutVisite.CONFIRMEE) {
            exiger(avant == StatutVisite.DEMANDEE, "Seule une demande peut être confirmée.");
            verifierOffreActive(annonce);
            verifierPeriodeDisponible(annonce, visite.getDebut(), visite.getFin());
        } else if (cible == StatutVisite.REFUSEE) {
            exiger(avant == StatutVisite.DEMANDEE, "Seule une demande peut être refusée.");
        } else if (cible == StatutVisite.ANNULEE) {
            exiger(
                (avant == StatutVisite.DEMANDEE || avant == StatutVisite.CONFIRMEE) && maintenant.isBefore(visite.getDebut()),
                "Annulation possible uniquement avant le début d'une visite demandée ou confirmée."
            );
        } else if (cible == StatutVisite.REALISEE) {
            exiger(avant == StatutVisite.CONFIRMEE && !maintenant.isBefore(visite.getFin()), "La visite doit être confirmée et terminée.");
            exiger(resultat != null && !resultat.isBlank() && resultat.length() <= 10000, "Renseignez un résultat de 1 à 10 000 caractères.");
            visite.setResultat(resultat.strip());
        } else {
            throw BusinessException.conflict("Transition de visite invalide.");
        }

        visite.setStatut(cible);
        outboxService.publierTransitionF3(OutboxEvent.AGREGAT_VISITE, visite.getId(), annonce.getId(), avant, cible);
        return VisiteResponse.depuis(visite);
    }

    /** Règle C2 : ordre de verrouillage constant (Bien puis Agent) pour éviter les interblocages. */
    private void verrouillerBienEtAgent(Annonce annonce) {
        annonceRepository.verrouillerBien(annonce.getBien().getId()).orElseThrow(this::introuvable);
        utilisateurRepository.findByIdForUpdate(annonce.getAgent().getId()).orElseThrow(this::introuvable);
    }

    private void verifierOffreActive(Annonce annonce) {
        exiger(annonce.getStatut() == StatutAnnonce.PUBLIEE && annonce.getBien().isActif(), "Cette offre n'est plus disponible.");
        utilisateurCourant.verifierAgent(annonce.getAgent());
        exiger(
            annonceRepository.compterIndisponibilites(annonce.getBien().getId(), annonce.getDateDisponibilite()) == 0,
            "Cette offre est indisponible à la date d'entrée en location."
        );
        exiger(
            affectationRepository.existsByBien_IdAndAgent_IdAndActifTrue(annonce.getBien().getId(), annonce.getAgent().getId()),
            "Affectation inactive."
        );
    }

    private void verifierPeriodeDisponible(Annonce annonce, LocalDateTime debut, LocalDateTime fin) {
        exiger(
            debut != null && fin != null && debut.isAfter(LocalDateTime.now()) && debut.isBefore(fin),
            "Choisissez un intervalle futur avec une fin après le début."
        );
        Long agentId = annonce.getAgent().getId();
        Long bienId = annonce.getBien().getId();

        exiger(
            creneauRepository.existsByAgent_IdAndDebutLessThanEqualAndFinGreaterThanEqual(agentId, debut, fin),
            "La visite doit tenir dans un créneau de l'agent."
        );
        exiger(
            visiteRepository.compterIndisponibilites(bienId, debut.toLocalDate(), fin.minusNanos(1).toLocalDate()) == 0,
            "Le bien est indisponible pendant la visite."
        );
        exiger(
            visiteRepository.compterConflits(agentId, bienId, debut, fin) == 0,
            "Une visite confirmée occupe déjà le bien ou l'agent."
        );
    }

    private void exiger(boolean condition, String message) {
        if (!condition) {
            throw BusinessException.conflict(message);
        }
    }

    private ResourceNotFoundException introuvable() {
        return new ResourceNotFoundException("Visite ou annonce introuvable.");
    }
}
