package ma.ensaj.proptech.repository.jpa;
import jakarta.persistence.LockModeType;
import ma.ensaj.proptech.entity.Candidature;
import ma.ensaj.proptech.entity.StatutCandidature;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CandidatureRepository extends JpaRepository<Candidature,Long> {
    boolean existsByAnnonce_Bien_IdAndStatutIn(Long bienId, Collection<StatutCandidature> statuts);
    Page<Candidature> findByCandidat_Id(Long id, Pageable page);
    boolean existsByAnnonce_IdAndCandidat_Id(Long annonce, Long candidat);
    @Query("""
            select c from Candidature c where c.annonce.agent.id=:agent and exists
            (select f.id from AffectationAgentBien f where f.bien=c.annonce.bien and f.agent.id=:agent and f.actif=true)
            """)
    Page<Candidature> dossiersAgent(@Param("agent") Long agent,Pageable page);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Candidature c where c.id=:id")
    Optional<Candidature> verrouiller(@Param("id") Long id);

    boolean existsByCandidat_IdAndAnnonce_Bien_IdAndStatut(
            Long candidatId, Long bienId, StatutCandidature statut);

    @Query("""
            select c from Candidature c
            join fetch c.candidat cand
            join fetch c.annonce a
            join fetch a.bien b
            where c.statut = ma.ensaj.proptech.entity.StatutCandidature.ACCEPTEE
              and b.actif = true
              and cand.actif = true
              and not exists (select ct.id from Contrat ct where ct.candidatureId = c.id)
            order by c.id desc
            """)
    List<Candidature> trouverAccepteesSansContrat();
}
