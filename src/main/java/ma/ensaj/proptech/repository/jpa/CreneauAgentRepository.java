package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.CreneauAgent;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CreneauAgentRepository extends JpaRepository<CreneauAgent, Long> {
    Page<CreneauAgent> findByAgent_IdOrderByDebutAscIdAsc(Long agentId, Pageable pagination);
    @Query("""
            select c from CreneauAgent c
            where c.agent.id = :agentId and c.debut < :fin and c.fin > :debut
            order by c.debut, c.id
            """)
    List<CreneauAgent> chercherSurPeriode(@Param("agentId") Long agentId,
            @Param("debut") LocalDateTime debut, @Param("fin") LocalDateTime fin);

    boolean existsByAgent_IdAndDebutLessThanEqualAndFinGreaterThanEqual(Long agentId, LocalDateTime debut, LocalDateTime fin);

    boolean existsByAgent_IdAndDebutLessThanAndFinGreaterThan(
            Long agentId, LocalDateTime nouvelleFin, LocalDateTime nouveauDebut);
}
