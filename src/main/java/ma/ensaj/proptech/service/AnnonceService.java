package ma.ensaj.proptech.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.AnnonceFormulaire;
import ma.ensaj.proptech.dto.request.FiltreCatalogue;
import ma.ensaj.proptech.dto.response.AnnonceResponse;
import ma.ensaj.proptech.dto.response.BienOptionResponse;
import ma.ensaj.proptech.entity.Annonce;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.StatutAnnonce;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.AffectationAgentBienRepository;
import ma.ensaj.proptech.repository.jpa.AnnonceRepository;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

/**
 * Service métier F2 — Gestion des annonces immobilières (brouillons, publication, catalogue, désactivation).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AnnonceService {

    private final UtilisateurCourant utilisateurCourant;
    private final BienRepository bienRepository;
    private final AffectationAgentBienRepository affectationRepository;
    private final AnnonceRepository annonceRepository;

    public Page<BienOptionResponse> listerBiensActifs(int page, int taille) {
        Utilisateur agent = utilisateurCourant.exigerAgent();
        Pageable pageable = creerPage(page, taille, Sort.by("reference").and(Sort.by("id")));
        return bienRepository.findAutorises(agent.getId(), pageable).map(AnnonceService::toBienOption);
    }

    @Transactional
    public AnnonceResponse creerBrouillon(AnnonceFormulaire formulaire) {
        Utilisateur agent = utilisateurCourant.exigerAgent();
        valider(formulaire);

        Annonce annonce = new Annonce();
        appliquerChamps(annonce, formulaire, agent.getId());
        annonce.setAgent(agent);
        annonce.setStatut(StatutAnnonce.BROUILLON);

        return toResponse(annonceRepository.save(annonce));
    }

    @Transactional
    public AnnonceResponse modifierBrouillon(Long id, AnnonceFormulaire formulaire) {
        Utilisateur agent = utilisateurCourant.exigerAgent();
        Annonce annonce = annonceRepository
            .findPourModification(id, agent.getId(), StatutAnnonce.BROUILLON)
            .orElseThrow(this::introuvable);

        verifierAffectation(annonce.getBien().getId(), agent.getId());
        valider(formulaire);

        if (!annonce.getBien().getId().equals(formulaire.getBienId()) && annonceRepository.compterPhotos(id) > 0) {
            throw new IllegalArgumentException("Retirez les photos avant de changer de bien.");
        }

        appliquerChamps(annonce, formulaire, agent.getId());
        return toResponse(annonce);
    }

    public AnnonceResponse consulterMonBrouillon(Long id) {
        Utilisateur agent = utilisateurCourant.exigerAgent();
        Annonce annonce = annonceRepository
            .findByIdAndAgent_IdAndStatut(id, agent.getId(), StatutAnnonce.BROUILLON)
            .orElseThrow(this::introuvable);
        verifierAffectation(annonce.getBien().getId(), agent.getId());
        return toResponse(annonce);
    }

    public AnnonceResponse consulterMonAnnonce(Long id) {
        Utilisateur agent = utilisateurCourant.exigerAgent();
        Annonce annonce = annonceRepository
            .findByIdAndAgent_Id(id, agent.getId())
            .orElseThrow(this::introuvable);
        verifierAffectation(annonce.getBien().getId(), agent.getId());
        return toResponse(annonce);
    }

    @Transactional
    public AnnonceResponse publier(Long id) {
        Utilisateur agent = utilisateurCourant.exigerAgent();
        Annonce annonce = annonceRepository.verrouillerAnnonce(id, agent.getId()).orElseThrow(this::introuvable);
        Long bienId = annonce.getBien().getId();

        verifierAffectation(bienId, agent.getId());
        if (annonce.getStatut() != StatutAnnonce.BROUILLON) {
            throw BusinessException.conflict("Seul un brouillon peut être publié.");
        }

        // Verrouiller le bien avant de contrôler les indisponibilités et l'unicité de publication.
        Bien bien = annonceRepository.verrouillerBien(bienId).orElseThrow(this::introuvable);
        if (!bien.isActif()) {
            throw BusinessException.conflict("Le bien est archivé.");
        }

        verifierDonneesPublication(annonce, bien);

        if (annonceRepository.compterIndisponibilites(bienId, annonce.getDateDisponibilite()) > 0) {
            throw BusinessException.conflict("Le bien est indisponible à la date indiquée.");
        }
        if (annonceRepository.existsByBien_IdAndStatut(bienId, StatutAnnonce.PUBLIEE)) {
            throw BusinessException.conflict("Une annonce est déjà publiée pour ce bien.");
        }

        annonce.setStatut(StatutAnnonce.PUBLIEE);
        return toResponse(annonce);
    }

    @Transactional
    public AnnonceResponse desactiver(Long id) {
        Utilisateur agent = utilisateurCourant.exigerAgent();
        Annonce annonce = annonceRepository.verrouillerAnnonce(id, agent.getId()).orElseThrow(this::introuvable);
        verifierAffectation(annonce.getBien().getId(), agent.getId());

        if (annonce.getStatut() != StatutAnnonce.PUBLIEE) {
            throw BusinessException.conflict("Seule une annonce publiée peut être désactivée.");
        }

        annonceRepository.verrouillerBien(annonce.getBien().getId()).orElseThrow(this::introuvable);
        annonce.setStatut(StatutAnnonce.DESACTIVEE);
        return toResponse(annonce);
    }

    @Transactional
    public void desactiverSiIncompatible(Long id) {
        Annonce annonce = annonceRepository.verrouillerPourControle(id).orElse(null);
        if (annonce == null || annonce.getStatut() != StatutAnnonce.PUBLIEE) {
            return;
        }
        Bien bien = annonceRepository.verrouillerBien(annonce.getBien().getId()).orElseThrow(this::introuvable);
        if (!bien.isActif() || annonceRepository.compterIndisponibilites(bien.getId(), annonce.getDateDisponibilite()) > 0) {
            annonce.setStatut(StatutAnnonce.DESACTIVEE);
        }
    }

    /** Vérifie périodiquement si des annonces publiées sont devenues incompatibles avec la disponibilité du bien. */
    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    @Transactional
    public void verifierDisponibilitesAnnonces() {
        for (Long id : annonceRepository.trouverIncompatibles(PageRequest.of(0, 100))) {
            desactiverSiIncompatible(id);
        }
    }

    public Page<AnnonceResponse> listerMesBrouillons(int page, int taille) {
        return listerMesAnnonces(StatutAnnonce.BROUILLON, page, taille);
    }

    public Page<AnnonceResponse> listerMesAnnonces(StatutAnnonce statut, int page, int taille) {
        Utilisateur agent = utilisateurCourant.exigerAgent();
        Pageable pageable = creerPage(page, taille, Sort.by(Sort.Direction.DESC, "id"));
        return annonceRepository.findAutorisees(agent.getId(), statut, pageable).map(this::toResponse);
    }

    public List<String> listerTypesBiens() {
        return bienRepository.findDistinctTypesActifs();
    }

    public Page<AnnonceResponse> catalogue(FiltreCatalogue filtre, int page, int taille) {
        utilisateurCourant.exigerParticipantVisites();
        if (filtre.budget() != null && filtre.budget().signum() <= 0) {
            throw new IllegalArgumentException("Le budget doit être strictement positif.");
        }
        if (filtre.surface() != null && filtre.surface().signum() <= 0) {
            throw new IllegalArgumentException("La surface doit être strictement positive.");
        }
        Pageable pageable = creerPage(page, taille, Sort.by("dateDisponibilite", "id"));
        return annonceRepository.catalogue(
            filtre.ville(), filtre.type(), filtre.budget(), filtre.surface(), filtre.date(), pageable
        ).map(this::toResponse);
    }

    public static AnnonceFormulaire toFormulaire(AnnonceResponse annonce) {
        AnnonceFormulaire form = new AnnonceFormulaire();
        form.setBienId(annonce.bien().id());
        form.setTitre(annonce.titre());
        form.setConditions(annonce.conditions());
        form.setLoyer(annonce.loyer());
        form.setCharges(annonce.charges());
        form.setDateDisponibilite(annonce.dateDisponibilite());
        return form;
    }

    public static BienOptionResponse toBienOption(Bien bien) {
        return new BienOptionResponse(
            bien.getId(), bien.getReference(), bien.getAdresse(), bien.getVille(), bien.getType(), bien.getSurface()
        );
    }

    private AnnonceResponse toResponse(Annonce a) {
        return new AnnonceResponse(
            a.getId(),
            a.getTitre(),
            a.getConditions(),
            a.getLoyer(),
            a.getCharges(),
            a.getDateDisponibilite(),
            a.getStatut(),
            toBienOption(a.getBien()),
            calculerCompletude(a)
        );
    }

    private int calculerCompletude(Annonce a) {
        int score = 0;
        if (a.getBien() != null) score++;
        if (a.getTitre() != null && !a.getTitre().isBlank()) score++;
        if (a.getConditions() != null && !a.getConditions().isBlank()) score++;
        if (a.getLoyer() != null && a.getLoyer().signum() > 0) score++;
        if (a.getCharges() != null && a.getCharges().signum() >= 0) score++;
        if (a.getDateDisponibilite() != null) score++;
        return score;
    }

    private void verifierDonneesPublication(Annonce a, Bien bien) {
        List<String> erreurs = new ArrayList<>();
        if (a.getTitre() == null || a.getTitre().isBlank()) erreurs.add("titre à renseigner");
        if (a.getConditions() == null || a.getConditions().isBlank()) erreurs.add("conditions de location à renseigner");
        if (a.getLoyer() == null || a.getLoyer().signum() <= 0) erreurs.add("loyer strictement positif requis");
        if (a.getCharges() == null || a.getCharges().signum() < 0) erreurs.add("charges à renseigner (0 DH accepté)");
        if (a.getDateDisponibilite() == null) erreurs.add("date de disponibilité à renseigner");
        if (bien.getAdresse() == null || bien.getAdresse().isBlank()
                || bien.getVille() == null || bien.getVille().isBlank()
                || bien.getSurface() == null || bien.getSurface().signum() <= 0) {
            erreurs.add("caractéristiques du bien à vérifier");
        }
        if (!erreurs.isEmpty()) {
            throw BusinessException.conflict("Publication refusée : " + String.join(" ; ", erreurs) + ".");
        }
    }

    private void appliquerChamps(Annonce annonce, AnnonceFormulaire form, Long agentId) {
        verifierAffectation(form.getBienId(), agentId);
        Bien bien = bienRepository.findById(form.getBienId()).orElseThrow(this::introuvable);
        if (!bien.isActif()) {
            throw new IllegalArgumentException("Le bien est archivé.");
        }
        annonce.setBien(bien);
        annonce.setTitre(form.getTitre().strip());
        annonce.setConditions(form.getConditions());
        annonce.setLoyer(form.getLoyer());
        annonce.setCharges(form.getCharges());
        annonce.setDateDisponibilite(form.getDateDisponibilite());
    }

    private void verifierAffectation(Long bienId, Long agentId) {
        if (!affectationRepository.existsByBien_IdAndAgent_IdAndActifTrue(bienId, agentId)) {
            throw introuvable();
        }
    }

    private void valider(AnnonceFormulaire form) {
        if (form == null) {
            throw new IllegalArgumentException("Le formulaire est obligatoire.");
        }
        if (form.getBienId() == null) {
            throw new IllegalArgumentException("Le bien immobilier est obligatoire.");
        }
        if (form.getTitre() == null || form.getTitre().isBlank() || form.getTitre().strip().length() > 150) {
            throw new IllegalArgumentException("Le titre est obligatoire (150 caractères maximum).");
        }
        if (form.getConditions() != null && form.getConditions().length() > 4000) {
            throw new IllegalArgumentException("Les conditions ne doivent pas dépasser 4000 caractères.");
        }
        if (form.getLoyer() != null && form.getLoyer().signum() <= 0) {
            throw new IllegalArgumentException("Le loyer doit être strictement positif.");
        }
        if (form.getCharges() != null && form.getCharges().signum() < 0) {
            throw new IllegalArgumentException("Les charges ne peuvent pas être négatives.");
        }
    }

    public static Pageable creerPage(int page, int taille, Sort sort) {
        if (page < 0 || taille < 1 || taille > 100) {
            throw new IllegalArgumentException("Paramètres de pagination invalides (page >= 0, 1 <= taille <= 100).");
        }
        return PageRequest.of(page, taille, sort);
    }

    private ResourceNotFoundException introuvable() {
        return new ResourceNotFoundException("Annonce ou bien autorisé introuvable.");
    }
}
