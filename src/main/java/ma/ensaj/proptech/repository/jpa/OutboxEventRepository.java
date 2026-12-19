package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutOutbox;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, String> {

    @Query("""
        SELECT e
          FROM OutboxEvent e
         WHERE e.typeAgregat = :typeAgregat
           AND (
               (e.statut = ma.ensaj.proptech.entity.StatutOutbox.PENDING
                AND e.prochaineReprise <= :maintenant)
               OR (e.statut = ma.ensaj.proptech.entity.StatutOutbox.PROCESSING
                   AND e.bailJusqua IS NOT NULL
                   AND e.bailJusqua < :maintenant)
           )
         ORDER BY e.creeLe ASC
        """)
    List<OutboxEvent> trouverCandidatsAReserver(
            @Param("typeAgregat") String typeAgregat,
            @Param("maintenant") LocalDateTime maintenant,
            Pageable pageable);

    @Query("""
        SELECT e
          FROM OutboxEvent e
         WHERE e.typeAgregat IN :typesAgregats
           AND (
               (e.statut = ma.ensaj.proptech.entity.StatutOutbox.PENDING
                AND e.prochaineReprise <= :maintenant)
               OR (e.statut = ma.ensaj.proptech.entity.StatutOutbox.PROCESSING
                   AND e.bailJusqua IS NOT NULL
                   AND e.bailJusqua < :maintenant)
           )
         ORDER BY e.creeLe ASC
        """)
    List<OutboxEvent> trouverCandidatsAReserverPourTypes(
            @Param("typesAgregats") Collection<String> typesAgregats,
            @Param("maintenant") LocalDateTime maintenant,
            Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE OutboxEvent e
           SET e.statut = ma.ensaj.proptech.entity.StatutOutbox.PROCESSING,
               e.jetonBail = :jeton,
               e.bailJusqua = :bailJusqua
         WHERE e.id = :id
           AND (
               (e.statut = ma.ensaj.proptech.entity.StatutOutbox.PENDING
                AND e.prochaineReprise <= :maintenant)
               OR (e.statut = ma.ensaj.proptech.entity.StatutOutbox.PROCESSING
                   AND e.bailJusqua IS NOT NULL
                   AND e.bailJusqua < :maintenant)
           )
        """)
    int reserverAvecBail(
            @Param("id") String id,
            @Param("jeton") String jeton,
            @Param("bailJusqua") LocalDateTime bailJusqua,
            @Param("maintenant") LocalDateTime maintenant);

    Optional<OutboxEvent> findTopByTypeAgregatAndAgregatIdOrderByCreeLeDesc(
            String typeAgregat, Long agregatId);

    long countByTypeAgregatAndAgregatId(String typeAgregat, Long agregatId);

    List<OutboxEvent> findByStatutOrderByCreeLeDesc(StatutOutbox statut);
}
