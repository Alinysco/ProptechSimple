package ma.ensaj.proptech.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.DisponibiliteCreateRequest;
import ma.ensaj.proptech.dto.request.DisponibiliteUpdateRequest;
import ma.ensaj.proptech.dto.response.DisponibiliteResponse;
import ma.ensaj.proptech.dto.response.VerificationDisponibiliteResponse;
import ma.ensaj.proptech.entity.Annonce;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Disponibilite;
import ma.ensaj.proptech.entity.StatutAnnonce;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutVersionContrat;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.AnnonceRepository;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.DisponibiliteRepository;
import ma.ensaj.proptech.repository.jpa.VersionContratRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DisponibiliteService {

    private static final List<StatutContrat> STATUTS_CONTRATS_BLOQUANTS = List.of(
        StatutContrat.SIGNE, StatutContrat.ACTIF
    );

    private final DisponibiliteRepository disponibiliteRepository;
    private final BienRepository bienRepository;
    private final VersionContratRepository versionContratRepository;
    private final AnnonceRepository annonceRepository;
    private final UtilisateurCourant utilisateurCourant;

    @Transactional
    public DisponibiliteResponse create(Long bienId, DisponibiliteCreateRequest request) {
        utilisateurCourant.verifierGestionnaire();
        Bien bien = getBienActifForUpdate(bienId);
        verifierPeriode(request.debut(), request.fin());

        Disponibilite disponibilite = new Disponibilite();
        disponibilite.setBien(bien);
        disponibilite.setDebut(request.debut());
        disponibilite.setFin(request.fin());
        disponibilite.setMotif(request.motif());
        disponibilite.setBloquante(request.bloquante());

        Disponibilite saved = disponibiliteRepository.saveAndFlush(disponibilite);
        if (saved.isBloquante()) {
            desactiverAnnoncesIncompatibles(bienId);
        }
        return toResponse(saved);
    }

    public DisponibiliteResponse findById(Long bienId, Long id) {
        Bien bien = getBienOrThrow(bienId);
        utilisateurCourant.verifierConsultationBien(bien);
        return toResponse(getDisponibiliteOrThrow(bienId, id));
    }

    public Page<DisponibiliteResponse> findByBien(Long bienId, Pageable pageable) {
        Bien bien = getBienOrThrow(bienId);
        utilisateurCourant.verifierConsultationBien(bien);
        return disponibiliteRepository.findByBien_Id(bienId, pageable).map(this::toResponse);
    }

    @Transactional
    public DisponibiliteResponse update(Long bienId, Long id, DisponibiliteUpdateRequest request) {
        utilisateurCourant.verifierGestionnaire();
        getBienActifForUpdate(bienId);
        verifierPeriode(request.debut(), request.fin());

        Disponibilite disponibilite = getDisponibiliteOrThrow(bienId, id);
        disponibilite.setDebut(request.debut());
        disponibilite.setFin(request.fin());
        disponibilite.setMotif(request.motif());
        disponibilite.setBloquante(request.bloquante());
        disponibiliteRepository.flush();
        if (disponibilite.isBloquante()) {
            desactiverAnnoncesIncompatibles(bienId);
        }
        return toResponse(disponibilite);
    }

    @Transactional
    public void delete(Long bienId, Long id) {
        utilisateurCourant.verifierGestionnaire();
        getBienActifForUpdate(bienId);
        disponibiliteRepository.delete(getDisponibiliteOrThrow(bienId, id));
    }

    public VerificationDisponibiliteResponse verifierDisponibilite(Long bienId, LocalDate debut, LocalDate fin) {
        Bien bien = getBienOrThrow(bienId);
        utilisateurCourant.verifierConsultationBien(bien);
        return new VerificationDisponibiliteResponse(bienId, debut, fin, estDisponible(bien, debut, fin));
    }

    public boolean estDisponible(Bien bien, LocalDate debut, LocalDate fin) {
        verifierPeriode(debut, fin);
        if (!bien.isActif()) {
            return false;
        }
        boolean aucuneIndisponibilite = disponibiliteRepository.countChevauchementsBloquants(bien.getId(), debut, fin) == 0;
        boolean aucunContratBloquant = versionContratRepository.countChevauchementsActifs(
            bien.getId(), debut, fin, STATUTS_CONTRATS_BLOQUANTS, StatutVersionContrat.VALIDEE
        ) == 0;
        return aucuneIndisponibilite && aucunContratBloquant;
    }

    private void desactiverAnnoncesIncompatibles(Long bienId) {
        for (Annonce annonce : annonceRepository.trouverPublieesIncompatiblesPourBien(bienId)) {
            annonce.setStatut(StatutAnnonce.DESACTIVEE);
        }
    }

    private DisponibiliteResponse toResponse(Disponibilite d) {
        return new DisponibiliteResponse(
            d.getId(),
            d.getBien().getId(),
            d.getDebut(),
            d.getFin(),
            d.getMotif(),
            d.isBloquante()
        );
    }

    private Bien getBienOrThrow(Long bienId) {
        return bienRepository.findById(bienId)
            .orElseThrow(() -> new ResourceNotFoundException("Bien introuvable : " + bienId));
    }

    private Bien getBienActifForUpdate(Long bienId) {
        Bien bien = bienRepository.findByIdForUpdate(bienId)
            .orElseThrow(() -> new ResourceNotFoundException("Bien introuvable : " + bienId));
        if (!bien.isActif()) {
            throw BusinessException.conflict("Impossible de modifier les disponibilités d'un bien archivé.");
        }
        return bien;
    }

    private Disponibilite getDisponibiliteOrThrow(Long bienId, Long id) {
        return disponibiliteRepository.findByIdAndBien_Id(id, bienId)
            .orElseThrow(() -> new ResourceNotFoundException("Période introuvable : " + id));
    }

    private void verifierPeriode(LocalDate debut, LocalDate fin) {
        if (debut == null) {
            throw new IllegalArgumentException("La date de début est obligatoire.");
        }
        if (fin != null && fin.isBefore(debut)) {
            throw new IllegalArgumentException("La date de fin doit être supérieure ou égale à la date de début.");
        }
    }
}
