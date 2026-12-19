package ma.ensaj.proptech.repository.jpa;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import ma.ensaj.proptech.entity.AffectationAgentBien;

public interface AffectationAgentBienRepository
        extends JpaRepository<AffectationAgentBien, Long> {

    long countByActifTrue();

    // Vérifier une affectation active
    boolean existsByBien_IdAndAgent_IdAndActifTrue(
        Long bienId,
        Long agentId
    );

    // Récupérer une affectation, active ou inactive
    Optional<AffectationAgentBien> findByBien_IdAndAgent_Id(
        Long bienId,
        Long agentId
    );

    // Lister les agents affectés à un bien
    Page<AffectationAgentBien> findByBien_IdAndActifTrue(
        Long bienId,
        Pageable pageable
    );

    // Lister les biens affectés à un agent
    Page<AffectationAgentBien> findByAgent_IdAndActifTrue(
        Long agentId,
        Pageable pageable
    );

    // Historique des affectations d'un bien
    Page<AffectationAgentBien> findByBien_Id(
        Long bienId,
        Pageable pageable
    );

    // Vérifier si un bien possède des affectations actives
    boolean existsByBien_IdAndActifTrue(Long bienId);
}
