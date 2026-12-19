package ma.ensaj.proptech.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.AffectationAgentBienRequest;
import ma.ensaj.proptech.dto.response.AffectationAgentBienResponse;
import ma.ensaj.proptech.entity.AffectationAgentBien;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.AffectationAgentBienRepository;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AffectationAgentBienService {

    private final AffectationAgentBienRepository affectationRepository;
    private final BienRepository bienRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final UtilisateurCourant utilisateurCourant;

    @Transactional
    public AffectationAgentBienResponse affecter(AffectationAgentBienRequest request) {
        utilisateurCourant.verifierGestionnaire();

        Bien bien = getBienActifForUpdate(request.bienId());
        Utilisateur agent = utilisateurRepository.findByIdForUpdate(request.agentId())
            .orElseThrow(() -> new ResourceNotFoundException("Agent introuvable."));

        if (!agent.isActif()) {
            throw BusinessException.conflict("Cet agent est désactivé.");
        }
        if (!"AGENT".equals(agent.getRole().getNom())) {
            throw BusinessException.conflict("Cet utilisateur ne possède pas le rôle AGENT.");
        }

        AffectationAgentBien affectation = affectationRepository
            .findByBien_IdAndAgent_Id(bien.getId(), agent.getId())
            .orElseGet(() -> {
                AffectationAgentBien nouvelle = new AffectationAgentBien();
                nouvelle.setBien(bien);
                nouvelle.setAgent(agent);
                return nouvelle;
            });

        affectation.setActif(true);
        return toResponse(affectationRepository.save(affectation));
    }

    @Transactional
    public void desaffecter(Long bienId, Long agentId) {
        utilisateurCourant.verifierGestionnaire();
        getBienActifForUpdate(bienId);

        AffectationAgentBien affectation = affectationRepository
            .findByBien_IdAndAgent_Id(bienId, agentId)
            .orElseThrow(() -> new ResourceNotFoundException("Affectation introuvable."));

        affectation.setActif(false);
    }

    public Page<AffectationAgentBienResponse> findByBien(Long bienId, Pageable pageable) {
        utilisateurCourant.verifierGestionnaire();
        verifierExistenceBien(bienId);
        return affectationRepository.findByBien_IdAndActifTrue(bienId, pageable).map(this::toResponse);
    }

    public Page<AffectationAgentBienResponse> findByAgent(Long agentId, Pageable pageable) {
        utilisateurCourant.verifierGestionnaire();
        if (!utilisateurRepository.existsById(agentId)) {
            throw new ResourceNotFoundException("Utilisateur introuvable.");
        }
        return affectationRepository.findByAgent_IdAndActifTrue(agentId, pageable).map(this::toResponse);
    }

    public Page<AffectationAgentBienResponse> findHistoriqueByBien(Long bienId, Pageable pageable) {
        utilisateurCourant.verifierGestionnaire();
        verifierExistenceBien(bienId);
        return affectationRepository.findByBien_Id(bienId, pageable).map(this::toResponse);
    }

    private AffectationAgentBienResponse toResponse(AffectationAgentBien a) {
        return new AffectationAgentBienResponse(
            a.getId(),
            a.getBien().getId(),
            a.getBien().getReference(),
            a.getAgent().getId(),
            a.getAgent().getEmail(),
            a.isActif()
        );
    }

    private Bien getBienActifForUpdate(Long bienId) {
        Bien bien = bienRepository.findByIdForUpdate(bienId)
            .orElseThrow(() -> new ResourceNotFoundException("Bien introuvable : " + bienId));
        if (!bien.isActif()) {
            throw BusinessException.conflict("Impossible de modifier les affectations d'un bien archivé.");
        }
        return bien;
    }

    private void verifierExistenceBien(Long bienId) {
        if (!bienRepository.existsById(bienId)) {
            throw new ResourceNotFoundException("Bien introuvable : " + bienId);
        }
    }
}
