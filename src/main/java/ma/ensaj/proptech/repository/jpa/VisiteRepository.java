package ma.ensaj.proptech.repository.jpa;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import ma.ensaj.proptech.entity.StatutVisite;
import ma.ensaj.proptech.entity.Visite;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface VisiteRepository extends JpaRepository<Visite, Long> {
    boolean existsByAnnonce_Bien_IdAndStatutIn(Long bienId, Collection<StatutVisite> statuts);
    Page<Visite> findByCandidat_Id(Long candidatId, Pageable page);

    @Query("""
            select v from Visite v where v.agent.id = :agentId and exists
            (select f.id from AffectationAgentBien f where f.bien = v.annonce.bien
             and f.agent.id = :agentId and f.actif = true)
            """)
    Page<Visite> trouverPourAgent(@Param("agentId") Long agentId, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Visite v where v.id = :id")
    Optional<Visite> verrouiller(@Param("id") Long id);

    @Query("""
            select v from Visite v where v.statut=CONFIRMEE and (v.agent.id=:agentId or v.annonce.bien.id=:bienId)
            and v.debut < :fin and v.fin > :debut order by v.debut, v.fin
            """)
    java.util.List<Visite> confirmations(@Param("agentId") Long agentId, @Param("bienId") Long bienId,
            @Param("debut") LocalDateTime debut, @Param("fin") LocalDateTime fin);

    @Query("""
            select v from Visite v where v.agent.id=:agentId and v.statut=CONFIRMEE
            and v.debut < :fin and v.fin > :debut and exists
            (select f.id from AffectationAgentBien f where f.bien=v.annonce.bien and f.agent.id=:agentId and f.actif=true)
            order by v.debut,v.id
            """)
    java.util.List<Visite> semaineAgent(@Param("agentId") Long agentId, @Param("debut") LocalDateTime debut,
            @Param("fin") LocalDateTime fin);

    // Intervalles [début, fin) : deux visites consécutives sont compatibles.
    @Query("""
            select count(v) from Visite v where v.statut = CONFIRMEE
            and (v.agent.id = :agentId or v.annonce.bien.id = :bienId)
            and v.debut < :fin and v.fin > :debut
            """)
    long compterConflits(@Param("agentId") Long agentId, @Param("bienId") Long bienId,
            @Param("debut") LocalDateTime debut, @Param("fin") LocalDateTime fin);

    @Query("""
            select count(d) from Disponibilite d where d.bien.id = :bienId and d.bloquante = true
            and d.debut <= :dernierJour and (d.fin is null or d.fin >= :premierJour)
            """)
    long compterIndisponibilites(@Param("bienId") Long bienId,
            @Param("premierJour") java.time.LocalDate premierJour,
            @Param("dernierJour") java.time.LocalDate dernierJour);
}
