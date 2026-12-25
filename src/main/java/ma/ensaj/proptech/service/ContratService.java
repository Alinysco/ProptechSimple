package ma.ensaj.proptech.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.ContratAvenantRequest;
import ma.ensaj.proptech.dto.request.ContratCreateRequest;
import ma.ensaj.proptech.dto.request.OtpVerificationRequest;
import ma.ensaj.proptech.dto.response.ContratResponse;
import ma.ensaj.proptech.dto.response.JournalAuditResponse;
import ma.ensaj.proptech.dto.response.OtpResponse;
import ma.ensaj.proptech.dto.response.VersionContratResponse;
import ma.ensaj.proptech.entity.Annonce;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Candidature;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.JournalAudit;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.StatutAnnonce;
import ma.ensaj.proptech.entity.StatutCandidature;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.entity.StatutVersionContrat;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.entity.VersionContrat;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.OtpException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.AnnonceRepository;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.CandidatureRepository;
import ma.ensaj.proptech.repository.jpa.ContratRepository;
import ma.ensaj.proptech.repository.jpa.EcheanceRepository;
import ma.ensaj.proptech.repository.jpa.JournalAuditRepository;
import ma.ensaj.proptech.repository.jpa.PaiementRepository;
import ma.ensaj.proptech.repository.jpa.RoleRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.repository.jpa.VersionContratRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

/**
 * Service métier F4 — Cycle de vie complet des contrats :
 * création, validation, signature (avec verrou C1), activation atomique par OTP,
 * avenants versionnés, génération idempotente des échéances, audit et Outbox.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ContratService {

    private static final List<StatutContrat> STATUTS_BLOQUANTS = List.of(StatutContrat.SIGNE, StatutContrat.ACTIF);
    private static final List<StatutPaiement> STATUTS_PAIEMENT_BLOQUANTS = List.of(StatutPaiement.DECLARE, StatutPaiement.CONFIRME);

    private final ContratRepository contratRepository;
    private final VersionContratRepository versionContratRepository;
    private final EcheanceRepository echeanceRepository;
    private final PaiementRepository paiementRepository;
    private final JournalAuditRepository journalAuditRepository;
    private final BienRepository bienRepository;
    private final CandidatureRepository candidatureRepository;
    private final AnnonceRepository annonceRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final RoleRepository roleRepository;
    private final OtpService otpService;
    private final UtilisateurCourant utilisateurCourant;
    private final OutboxService outboxService;

    public record BienOption(Long id, String reference, String ville, String adresse) {}
    public record LocataireOption(Long id, String email, String role) {}
    public record CandidatureOption(
        Long id,
        Long bienId,
        String bienReference,
        Long candidatId,
        String candidatEmail,
        String titreAnnonce,
        BigDecimal loyerAnnonce,
        BigDecimal chargesAnnonce,
        LocalDate dateDisponibilite
    ) {}

    public List<BienOption> listerBiensActifs() {
        utilisateurCourant.verifierGestionnaire();
        List<BienOption> options = new ArrayList<>();
        for (Bien b : bienRepository.findByActifTrue(PageRequest.of(0, 200, Sort.by("reference").ascending()))) {
            options.add(new BienOption(b.getId(), b.getReference(), b.getVille(), b.getAdresse()));
        }
        return options;
    }

    public List<LocataireOption> listerLocatairesActifs() {
        utilisateurCourant.verifierGestionnaire();
        List<LocataireOption> options = new ArrayList<>();
        Set<Long> idsAjoutes = new HashSet<>();
        for (Utilisateur u : utilisateurRepository.findByRole_NomAndActifTrueOrderByEmailAsc("LOCATAIRE")) {
            if (idsAjoutes.add(u.getId())) {
                options.add(new LocataireOption(u.getId(), u.getEmail(), u.getRole().getNom()));
            }
        }
        for (Candidature c : candidatureRepository.trouverAccepteesSansContrat()) {
            Utilisateur cand = c.getCandidat();
            if (cand.isActif() && idsAjoutes.add(cand.getId())) {
                options.add(new LocataireOption(cand.getId(), cand.getEmail(), cand.getRole().getNom()));
            }
        }
        return options;
    }

    public List<CandidatureOption> listerCandidaturesAcceptees() {
        utilisateurCourant.verifierGestionnaire();
        List<CandidatureOption> options = new ArrayList<>();
        for (Candidature c : candidatureRepository.trouverAccepteesSansContrat()) {
            Annonce annonce = c.getAnnonce();
            Bien bien = annonce.getBien();
            Utilisateur cand = c.getCandidat();
            options.add(new CandidatureOption(
                c.getId(),
                bien.getId(),
                bien.getReference(),
                cand.getId(),
                cand.getEmail(),
                annonce.getTitre(),
                annonce.getLoyer(),
                annonce.getCharges(),
                annonce.getDateDisponibilite()
            ));
        }
        return options;
    }

    public Page<ContratResponse> lister(StatutContrat statut, Long bienId, Pageable pageable) {
        Utilisateur courant = utilisateurCourant.get();
        String role = courant.getRole().getNom();

        Long locataireId = null;
        Long proprietaireId = null;
        if ("LOCATAIRE".equals(role)) {
            locataireId = courant.getId();
        } else if ("PROPRIETAIRE".equals(role)) {
            proprietaireId = courant.getId();
        } else if (!"GESTIONNAIRE".equals(role)) {
            throw new AccessDeniedException("Accès aux contrats non autorisé pour ce rôle.");
        }

        return contratRepository
            .findPourConsultation(statut, bienId, locataireId, proprietaireId, pageable)
            .map(this::toContratResponse);
    }

    public ContratResponse trouverParId(Long contratId) {
        Utilisateur courant = utilisateurCourant.get();
        Contrat contrat = chargerContrat(contratId);
        verifierDroitLecture(contrat, courant);
        return toContratResponse(contrat);
    }

    public List<VersionContratResponse> listerVersions(Long contratId) {
        Utilisateur courant = utilisateurCourant.get();
        Contrat contrat = chargerContrat(contratId);
        verifierDroitLecture(contrat, courant);

        List<VersionContratResponse> resultats = new ArrayList<>();
        for (VersionContrat v : versionContratRepository.findByContrat_IdOrderByNumeroAsc(contratId)) {
            resultats.add(toVersionResponse(v));
        }
        return resultats;
    }

    public List<JournalAuditResponse> listerAudit(Long contratId) {
        Utilisateur courant = utilisateurCourant.get();
        Contrat contrat = chargerContrat(contratId);
        verifierDroitLecture(contrat, courant);

        List<JournalAuditResponse> resultats = new ArrayList<>();
        for (JournalAudit a : journalAuditRepository.findByContrat_IdOrderByDateActionDesc(contratId)) {
            resultats.add(new JournalAuditResponse(
                a.getId(),
                a.getContrat().getId(),
                a.getAuteur().getId(),
                a.getAuteur().getEmail(),
                a.getAction(),
                a.getDateAction(),
                a.getDetails()
            ));
        }
        return resultats;
    }

    @Transactional
    public ContratResponse creer(ContratCreateRequest request) {
        Utilisateur gestionnaire = utilisateurCourant.verifierGestionnaire();

        String reference = request.reference().trim();
        if (contratRepository.existsByReference(reference)) {
            throw BusinessException.conflict("Un contrat avec la référence '" + reference + "' existe déjà.");
        }
        if (request.candidatureId() != null && contratRepository.existsByCandidatureId(request.candidatureId())) {
            throw BusinessException.conflict("Cette candidature est déjà associée à un contrat.");
        }

        validerParametresContrat(request.dateDebut(), request.dateFin(), request.loyer(), request.charges(), request.jourEcheance());

        Bien bien = bienRepository.findById(request.bienId())
            .orElseThrow(() -> new ResourceNotFoundException("Bien introuvable : " + request.bienId()));
        if (!bien.isActif()) {
            throw BusinessException.conflict("Impossible de créer un contrat sur un bien archivé.");
        }

        Candidature candidature = null;
        if (request.candidatureId() != null) {
            candidature = candidatureRepository.findById(request.candidatureId())
                .orElseThrow(() -> new ResourceNotFoundException("Candidature introuvable : " + request.candidatureId()));
            if (candidature.getStatut() != StatutCandidature.ACCEPTEE) {
                throw BusinessException.conflict("Seule une candidature acceptée peut être associée à un contrat.");
            }
            if (!candidature.getAnnonce().getBien().getId().equals(bien.getId())) {
                throw BusinessException.conflict("La candidature ne correspond pas au bien immobilier sélectionné.");
            }
        }

        Utilisateur locataire = utilisateurRepository.findById(request.locataireId())
            .orElseThrow(() -> new ResourceNotFoundException("Locataire introuvable : " + request.locataireId()));
        if (!locataire.isActif()) {
            throw new IllegalArgumentException("L'utilisateur sélectionné doit être actif.");
        }
        if (candidature != null
                && (candidature.getCandidat() == null || !candidature.getCandidat().getId().equals(locataire.getId()))) {
            throw BusinessException.conflict("Le locataire sélectionné ne correspond pas au candidat du dossier accepté.");
        }

        String roleActuel = locataire.getRole().getNom();
        boolean candidatPromu = false;
        if ("CANDIDAT".equals(roleActuel)) {
            boolean dossierAccepte = (candidature != null)
                || candidatureRepository.existsByCandidat_IdAndAnnonce_Bien_IdAndStatut(
                    locataire.getId(), bien.getId(), StatutCandidature.ACCEPTEE
                );
            if (!dossierAccepte) {
                throw new IllegalArgumentException(
                    "Un candidat ne peut devenir locataire que s'il dispose d'une candidature acceptée pour ce bien."
                );
            }
            Role roleLocataire = roleRepository.findByNom("LOCATAIRE")
                .orElseThrow(() -> new ResourceNotFoundException("Rôle LOCATAIRE introuvable."));
            locataire.setRole(roleLocataire);
            locataire = utilisateurRepository.save(locataire);
            candidatPromu = true;
        } else if (!"LOCATAIRE".equals(roleActuel)) {
            throw new IllegalArgumentException("L'utilisateur sélectionné doit être un locataire actif ou un candidat accepté.");
        }

        Contrat contrat = new Contrat();
        contrat.setReference(reference);
        contrat.setBien(bien);
        contrat.setLocataire(locataire);
        contrat.setGestionnaire(gestionnaire);
        contrat.setCandidatureId(request.candidatureId());
        contrat.setStatut(StatutContrat.BROUILLON);
        contrat = contratRepository.save(contrat);

        VersionContrat version = new VersionContrat();
        version.setContrat(contrat);
        version.setNumero(1);
        version.setDateDebut(request.dateDebut());
        version.setDateFin(request.dateFin());
        version.setLoyer(request.loyer().setScale(2, RoundingMode.HALF_UP));
        version.setCharges(request.charges().setScale(2, RoundingMode.HALF_UP));
        version.setJourEcheance(request.jourEcheance());
        version.setStatut(StatutVersionContrat.VALIDEE);
        version.setDateEffet(request.dateDebut());
        version.setAuteur(gestionnaire);
        version.setMotif(
            (request.motif() == null || request.motif().isBlank()) ? "Création initiale du contrat" : request.motif().trim()
        );
        version = versionContratRepository.save(version);

        String detailsAudit = "Contrat créé en brouillon (version 1 : "
            + version.getDateDebut() + " au " + version.getDateFin() + ").";
        if (candidatPromu) {
            detailsAudit += " Candidat promu au rôle LOCATAIRE.";
        }
        enregistrerAudit(contrat, gestionnaire, "CREATION_CONTRAT", detailsAudit);
        publierOutbox("CONTRAT_CREE", contrat, version);

        return toResponse(contrat, version);
    }

    @Transactional
    public ContratResponse valider(Long contratId) {
        Utilisateur gestionnaire = utilisateurCourant.verifierGestionnaire();
        Contrat contrat = chargerContratPourModification(contratId);

        validerTransition(contrat.getStatut(), StatutContrat.VALIDE);
        contrat.setStatut(StatutContrat.VALIDE);
        contrat = contratRepository.save(contrat);

        VersionContrat versionCourante = chargerVersionCourante(contratId);
        enregistrerAudit(contrat, gestionnaire, "VALIDATION_CONTRAT", "Contrat validé par le gestionnaire.");
        publierOutbox("CONTRAT_VALIDE", contrat, versionCourante);

        return toResponse(contrat, versionCourante);
    }

    @Transactional
    public ContratResponse signer(Long contratId) {
        Utilisateur gestionnaire = utilisateurCourant.verifierGestionnaire();
        Contrat contratInitial = chargerContrat(contratId);

        // Règle C1 : verrouiller le Bien avant le Contrat pour sérialiser les signatures concurrentes.
        Long bienId = contratInitial.getBien().getId();
        verrouillerBien(bienId);
        Contrat contrat = chargerContratPourModification(contratId);

        validerTransition(contrat.getStatut(), StatutContrat.SIGNE);
        VersionContrat versionCourante = chargerVersionCourante(contratId);
        verifierAbsenceChevauchement(bienId, versionCourante.getDateDebut(), versionCourante.getDateFin(), contratId);

        contrat.setStatut(StatutContrat.SIGNE);
        contrat = contratRepository.saveAndFlush(contrat);
        desactiverAnnoncesIncompatibles(bienId);

        enregistrerAudit(contrat, gestionnaire, "SIGNATURE_CONTRAT",
            "Contrat signé (période réservée du " + versionCourante.getDateDebut() + " au " + versionCourante.getDateFin() + ").");
        publierOutbox("CONTRAT_SIGNE", contrat, versionCourante);

        return toResponse(contrat, versionCourante);
    }

    @Transactional
    public OtpResponse demanderOtpActivation(Long contratId) {
        Utilisateur gestionnaire = utilisateurCourant.verifierGestionnaire();
        Contrat contrat = chargerContrat(contratId);

        validerTransition(contrat.getStatut(), StatutContrat.ACTIF);
        VersionContrat versionCourante = chargerVersionCourante(contratId);

        return otpService.generateOtp(gestionnaire.getId(), versionCourante.getId());
    }

    @Transactional(noRollbackFor = OtpException.class)
    public ContratResponse activer(Long contratId, OtpVerificationRequest otpRequest) {
        Utilisateur gestionnaire = utilisateurCourant.verifierGestionnaire();
        Contrat contratInitial = chargerContrat(contratId);

        // Règle C1 : verrouiller le Bien avant toute vérification de chevauchement ou mutation.
        Long bienId = contratInitial.getBien().getId();
        verrouillerBien(bienId);
        Contrat contrat = chargerContratPourModification(contratId);

        validerTransition(contrat.getStatut(), StatutContrat.ACTIF);
        VersionContrat versionCourante = chargerVersionCourante(contratId);
        verifierAbsenceChevauchement(bienId, versionCourante.getDateDebut(), versionCourante.getDateFin(), contratId);

        // Consommation atomique du code OTP dans la même transaction (lève OtpException si invalide).
        otpService.verifyAndConsume(
            gestionnaire.getId(), versionCourante.getId(), otpRequest.challengeId(), otpRequest.code()
        );

        contrat.setStatut(StatutContrat.ACTIF);
        contrat = contratRepository.saveAndFlush(contrat);
        desactiverAnnoncesIncompatibles(bienId);

        int nbEcheancesCreees = genererEcheancesManquantes(contrat, versionCourante);

        enregistrerAudit(contrat, gestionnaire, "ACTIVATION_CONTRAT",
            "Contrat activé après validation OTP (version " + versionCourante.getNumero()
                + ", " + nbEcheancesCreees + " échéance(s) générée(s)).");
        publierOutbox("CONTRAT_ACTIVE", contrat, versionCourante);

        return toResponse(contrat, versionCourante);
    }

    @Transactional
    public ContratResponse creerAvenant(Long contratId, ContratAvenantRequest request) {
        Utilisateur gestionnaire = utilisateurCourant.verifierGestionnaire();
        Contrat contratInitial = chargerContrat(contratId);

        Long bienId = contratInitial.getBien().getId();
        if (STATUTS_BLOQUANTS.contains(contratInitial.getStatut())) {
            verrouillerBien(bienId);
        }

        Contrat contrat = chargerContratPourModification(contratId);
        if (contrat.getStatut() == StatutContrat.TERMINE
                || contrat.getStatut() == StatutContrat.RESILIE
                || contrat.getStatut() == StatutContrat.ANNULE) {
            throw BusinessException.conflict("Impossible de créer un avenant sur un contrat au statut " + contrat.getStatut() + ".");
        }

        validerParametresContrat(request.dateDebut(), request.dateFin(), request.loyer(), request.charges(), request.jourEcheance());

        if (STATUTS_BLOQUANTS.contains(contrat.getStatut())) {
            verifierAbsenceChevauchement(bienId, request.dateDebut(), request.dateFin(), contratId);
        }

        VersionContrat versionActuelle = chargerVersionCourante(contratId);
        int prochainNumero = versionContratRepository
            .findTopByContrat_IdOrderByNumeroDesc(contratId)
            .map(v -> v.getNumero() + 1)
            .orElse(1);

        versionActuelle.setStatut(StatutVersionContrat.REMPLACEE);
        versionContratRepository.saveAndFlush(versionActuelle);

        VersionContrat nouvelleVersion = new VersionContrat();
        nouvelleVersion.setContrat(contrat);
        nouvelleVersion.setNumero(prochainNumero);
        nouvelleVersion.setDateDebut(request.dateDebut());
        nouvelleVersion.setDateFin(request.dateFin());
        nouvelleVersion.setLoyer(request.loyer().setScale(2, RoundingMode.HALF_UP));
        nouvelleVersion.setCharges(request.charges().setScale(2, RoundingMode.HALF_UP));
        nouvelleVersion.setJourEcheance(request.jourEcheance());
        nouvelleVersion.setStatut(StatutVersionContrat.VALIDEE);
        nouvelleVersion.setDateEffet(request.dateEffet());
        nouvelleVersion.setAuteur(gestionnaire);
        nouvelleVersion.setMotif(request.motif().trim());
        nouvelleVersion = versionContratRepository.saveAndFlush(nouvelleVersion);

        if (STATUTS_BLOQUANTS.contains(contrat.getStatut())) {
            desactiverAnnoncesIncompatibles(bienId);
        }
        if (contrat.getStatut() == StatutContrat.ACTIF) {
            ajusterEcheancesFuturesNonReglees(contrat, nouvelleVersion);
            genererEcheancesManquantes(contrat, nouvelleVersion);
        }

        enregistrerAudit(contrat, gestionnaire, "AVENANT_CONTRAT",
            "Version " + nouvelleVersion.getNumero() + " créée (effet le " + nouvelleVersion.getDateEffet()
                + ") — motif : " + nouvelleVersion.getMotif());
        publierOutbox("CONTRAT_AVENANT", contrat, nouvelleVersion);

        return toResponse(contrat, nouvelleVersion);
    }

    @Transactional
    public ContratResponse annuler(Long contratId, String motif) {
        return changerStatutTerminal(contratId, StatutContrat.ANNULE, "ANNULATION_CONTRAT", motif);
    }

    @Transactional
    public ContratResponse terminer(Long contratId, String motif) {
        return changerStatutTerminal(contratId, StatutContrat.TERMINE, "TERMINAISON_CONTRAT", motif);
    }

    @Transactional
    public ContratResponse resilier(Long contratId, String motif) {
        return changerStatutTerminal(contratId, StatutContrat.RESILIE, "RESILIATION_CONTRAT", motif);
    }

    // ==================== Règles métier simples (transitions, chevauchement, échéances) ====================

    private void validerTransition(StatutContrat actuel, StatutContrat cible) {
        boolean valide = false;
        if (actuel == StatutContrat.BROUILLON) {
            valide = (cible == StatutContrat.VALIDE || cible == StatutContrat.ANNULE);
        } else if (actuel == StatutContrat.VALIDE) {
            valide = (cible == StatutContrat.SIGNE || cible == StatutContrat.ANNULE);
        } else if (actuel == StatutContrat.SIGNE) {
            valide = (cible == StatutContrat.ACTIF || cible == StatutContrat.ANNULE);
        } else if (actuel == StatutContrat.ACTIF) {
            valide = (cible == StatutContrat.TERMINE || cible == StatutContrat.RESILIE);
        }
        if (!valide) {
            throw BusinessException.conflict("Transition de statut interdite : " + actuel + " -> " + cible + ".");
        }
    }

    private void validerParametresContrat(
            LocalDate dateDebut, LocalDate dateFin, BigDecimal loyer, BigDecimal charges, int jourEcheance) {
        if (dateDebut == null || dateFin == null || !dateDebut.isBefore(dateFin)) {
            throw new IllegalArgumentException("La date de début doit être strictement antérieure à la date de fin.");
        }
        if (loyer == null || loyer.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Le loyer doit être strictement positif.");
        }
        if (charges == null || charges.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Les charges ne peuvent pas être négatives.");
        }
        if (jourEcheance < 1 || jourEcheance > 28) {
            throw new IllegalArgumentException("Le jour d'échéance doit être compris entre 1 et 28.");
        }
    }

    private void verifierAbsenceChevauchement(Long bienId, LocalDate debut, LocalDate fin, Long contratExcluId) {
        List<VersionContrat> versionsActives = versionContratRepository.findVersionsActivesPourBien(
            bienId, STATUTS_BLOQUANTS, StatutVersionContrat.VALIDEE
        );
        for (VersionContrat v : versionsActives) {
            if (contratExcluId != null && contratExcluId.equals(v.getContrat().getId())) {
                continue;
            }
            // Chevauchement si debut <= autreFin ET fin >= autreDebut
            if (!debut.isAfter(v.getDateFin()) && !fin.isBefore(v.getDateDebut())) {
                throw BusinessException.conflict(
                    "Chevauchement détecté sur ce bien avec le contrat #" + v.getContrat().getId()
                        + " (" + v.getDateDebut() + " au " + v.getDateFin() + ")."
                );
            }
        }
    }

    private int genererEcheancesManquantes(Contrat contrat, VersionContrat version) {
        Set<String> periodesExistantes = echeanceRepository.findPeriodesByContratId(contrat.getId());
        BigDecimal montantMensuel = version.getLoyer().add(version.getCharges()).setScale(2, RoundingMode.HALF_UP);

        YearMonth moisCourant = YearMonth.from(version.getDateDebut());
        YearMonth moisFin = YearMonth.from(version.getDateFin());

        List<Echeance> nouvelles = new ArrayList<>();
        while (!moisCourant.isAfter(moisFin)) {
            String periode = moisCourant.toString();
            if (!periodesExistantes.contains(periode)) {
                Echeance e = new Echeance();
                e.setContrat(contrat);
                e.setPeriode(periode);
                e.setMontant(montantMensuel);
                e.setDateLimite(moisCourant.atDay(version.getJourEcheance()));
                nouvelles.add(e);
            }
            moisCourant = moisCourant.plusMonths(1);
        }

        if (!nouvelles.isEmpty()) {
            echeanceRepository.saveAll(nouvelles);
        }
        return nouvelles.size();
    }

    private void ajusterEcheancesFuturesNonReglees(Contrat contrat, VersionContrat nouvelleVersion) {
        BigDecimal nouveauMontant = nouvelleVersion.getLoyer()
            .add(nouvelleVersion.getCharges())
            .setScale(2, RoundingMode.HALF_UP);
        YearMonth moisEffet = YearMonth.from(nouvelleVersion.getDateEffet());

        for (Echeance echeance : echeanceRepository.findByContrat_IdOrderByPeriodeAsc(contrat.getId())) {
            YearMonth moisEcheance = YearMonth.parse(echeance.getPeriode());
            boolean aDesPaiements = paiementRepository.existsByEcheance_IdAndStatutIn(
                echeance.getId(), STATUTS_PAIEMENT_BLOQUANTS
            );
            // Préserver les échéances antérieures à la date d'effet ou déjà payées/déclarées.
            if (!moisEcheance.isBefore(moisEffet) && !aDesPaiements) {
                echeance.setMontant(nouveauMontant);
                echeance.setDateLimite(moisEcheance.atDay(nouvelleVersion.getJourEcheance()));
                echeanceRepository.save(echeance);
            }
        }
    }

    private ContratResponse changerStatutTerminal(Long contratId, StatutContrat cible, String actionAudit, String motif) {
        Utilisateur gestionnaire = utilisateurCourant.verifierGestionnaire();
        Contrat contrat = chargerContratPourModification(contratId);

        validerTransition(contrat.getStatut(), cible);
        contrat.setStatut(cible);
        contrat = contratRepository.save(contrat);

        VersionContrat versionCourante = chargerVersionCourante(contratId);
        String details = (motif == null || motif.isBlank())
            ? "Statut passé à " + cible + "."
            : "Statut passé à " + cible + " — motif : " + motif.trim();

        enregistrerAudit(contrat, gestionnaire, actionAudit, details);
        publierOutbox("CONTRAT_" + cible.name(), contrat, versionCourante);

        return toResponse(contrat, versionCourante);
    }

    // ==================== Méthodes utilitaires et conversions DTO ====================

    private ContratResponse toContratResponse(Contrat contrat) {
        VersionContrat versionCourante = versionContratRepository
            .findByContrat_IdAndStatut(contrat.getId(), StatutVersionContrat.VALIDEE)
            .orElse(null);
        return toResponse(contrat, versionCourante);
    }

    private ContratResponse toResponse(Contrat contrat, VersionContrat versionCourante) {
        return new ContratResponse(
            contrat.getId(),
            contrat.getReference(),
            contrat.getStatut(),
            contrat.getBien().getId(),
            contrat.getBien().getReference(),
            contrat.getLocataire().getId(),
            contrat.getLocataire().getEmail(),
            contrat.getGestionnaire().getId(),
            contrat.getGestionnaire().getEmail(),
            contrat.getCandidatureId(),
            contrat.getCreeLe(),
            versionCourante != null ? toVersionResponse(versionCourante) : null
        );
    }

    private VersionContratResponse toVersionResponse(VersionContrat v) {
        return new VersionContratResponse(
            v.getId(),
            v.getContrat().getId(),
            v.getNumero(),
            v.getDateDebut(),
            v.getDateFin(),
            v.getLoyer(),
            v.getCharges(),
            v.getJourEcheance(),
            v.getStatut(),
            v.getDateEffet(),
            v.getAuteur().getId(),
            v.getAuteur().getEmail(),
            v.getMotif(),
            v.getCreeLe()
        );
    }

    private void verrouillerBien(Long bienId) {
        bienRepository.findByIdForUpdate(bienId)
            .orElseThrow(() -> new ResourceNotFoundException("Bien introuvable : " + bienId));
    }

    private void desactiverAnnoncesIncompatibles(Long bienId) {
        for (Annonce annonce : annonceRepository.trouverPublieesIncompatiblesPourBien(bienId)) {
            annonce.setStatut(StatutAnnonce.DESACTIVEE);
        }
    }

    private Contrat chargerContrat(Long contratId) {
        return contratRepository.findById(contratId)
            .orElseThrow(() -> new ResourceNotFoundException("Contrat introuvable : " + contratId));
    }

    private Contrat chargerContratPourModification(Long contratId) {
        return contratRepository.findByIdForUpdate(contratId)
            .orElseThrow(() -> new ResourceNotFoundException("Contrat introuvable : " + contratId));
    }

    private VersionContrat chargerVersionCourante(Long contratId) {
        return versionContratRepository.findByContrat_IdAndStatut(contratId, StatutVersionContrat.VALIDEE)
            .orElseThrow(() -> new ResourceNotFoundException("Aucune version validée trouvée pour le contrat : " + contratId));
    }

    private void verifierDroitLecture(Contrat contrat, Utilisateur courant) {
        String role = courant.getRole().getNom();
        if ("GESTIONNAIRE".equals(role)) {
            return;
        }
        if ("LOCATAIRE".equals(role) && contrat.getLocataire().getId().equals(courant.getId())) {
            return;
        }
        if ("PROPRIETAIRE".equals(role) && contrat.getBien().getProprietaire().getId().equals(courant.getId())) {
            return;
        }
        throw new AccessDeniedException("Vous n'êtes pas autorisé à consulter ce contrat.");
    }

    private void enregistrerAudit(Contrat contrat, Utilisateur auteur, String action, String details) {
        JournalAudit audit = new JournalAudit();
        audit.setContrat(contrat);
        audit.setAuteur(auteur);
        audit.setAction(action);
        audit.setDetails(details);
        journalAuditRepository.save(audit);
    }

    private void publierOutbox(String eventType, Contrat contrat, VersionContrat version) {
        outboxService.publier(
            eventType,
            OutboxEvent.AGREGAT_CONTRAT,
            contrat.getId(),
            Map.of(
                "contratId", contrat.getId(),
                "reference", contrat.getReference(),
                "statut", contrat.getStatut().name(),
                "versionNumero", version.getNumero()
            )
        );
    }
}
