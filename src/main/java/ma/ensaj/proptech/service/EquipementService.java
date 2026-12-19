package ma.ensaj.proptech.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.EquipementCreateRequest;
import ma.ensaj.proptech.dto.request.EquipementUpdateRequest;
import ma.ensaj.proptech.dto.response.EquipementResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Equipement;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.EquipementRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EquipementService {

    private final EquipementRepository equipementRepository;
    private final BienRepository bienRepository;
    private final UtilisateurCourant utilisateurCourant;

    @Transactional
    public EquipementResponse create(Long bienId, EquipementCreateRequest request) {
        utilisateurCourant.verifierGestionnaire();
        Bien bien = getBienActifForUpdate(bienId);

        Equipement equipement = new Equipement();
        equipement.setNom(request.nom());
        equipement.setEtat(request.etat());
        equipement.setBien(bien);

        return toResponse(equipementRepository.save(equipement));
    }

    public EquipementResponse findById(Long bienId, Long id) {
        Bien bien = getBienOrThrow(bienId);
        utilisateurCourant.verifierConsultationBien(bien);
        return toResponse(getEquipementOrThrow(bienId, id));
    }

    public Page<EquipementResponse> findByBien(Long bienId, Pageable pageable) {
        Bien bien = getBienOrThrow(bienId);
        utilisateurCourant.verifierConsultationBien(bien);
        return equipementRepository.findByBien_Id(bienId, pageable).map(this::toResponse);
    }

    @Transactional
    public EquipementResponse update(Long bienId, Long id, EquipementUpdateRequest request) {
        utilisateurCourant.verifierGestionnaire();
        getBienActifForUpdate(bienId);

        Equipement equipement = getEquipementOrThrow(bienId, id);
        equipement.setNom(request.nom());
        equipement.setEtat(request.etat());
        return toResponse(equipement);
    }

    @Transactional
    public void delete(Long bienId, Long id) {
        utilisateurCourant.verifierGestionnaire();
        getBienActifForUpdate(bienId);
        equipementRepository.delete(getEquipementOrThrow(bienId, id));
    }

    private EquipementResponse toResponse(Equipement equipement) {
        return new EquipementResponse(
            equipement.getId(),
            equipement.getNom(),
            equipement.getEtat(),
            equipement.getBien().getId()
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
            throw BusinessException.conflict("Impossible de modifier les équipements d'un bien archivé.");
        }
        return bien;
    }

    private Equipement getEquipementOrThrow(Long bienId, Long id) {
        return equipementRepository.findByIdAndBien_Id(id, bienId)
            .orElseThrow(() -> new ResourceNotFoundException("Équipement introuvable : " + id));
    }
}
