package ma.ensaj.proptech.repository.jpa;

import jakarta.persistence.LockModeType;
import ma.ensaj.proptech.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface AnnonceRepository extends JpaRepository<Annonce, Long> {
    @Query("select a from Annonce a where a.agent.id = :agentId and a.statut = :statut and exists "
            + "(select f.id from AffectationAgentBien f where f.bien = a.bien and f.agent.id = :agentId and f.actif = true)")
    Page<Annonce> findAutorisees(@Param("agentId") Long agentId, @Param("statut") StatutAnnonce statut,
                                Pageable pageable);

    String INCOMPATIBLE = """
            (a.bien.actif = false
             or exists (select d.id from Disponibilite d where d.bien = a.bien
                 and d.bloquante = true and d.debut <= a.dateDisponibilite and (d.fin is null or d.fin >= a.dateDisponibilite))
             or exists (select v.id from VersionContrat v where v.contrat.bien = a.bien
                 and v.contrat.statut in (ma.ensaj.proptech.entity.StatutContrat.SIGNE, ma.ensaj.proptech.entity.StatutContrat.ACTIF)
                 and v.statut = ma.ensaj.proptech.entity.StatutVersionContrat.VALIDEE
                 and v.dateDebut <= a.dateDisponibilite and v.dateFin >= a.dateDisponibilite))
            """;

    @Query("select count(a) from Annonce a where a.id=:id and a.statut=PUBLIEE and not " + INCOMPATIBLE)
    long compterVisible(@Param("id") Long id);

    @Query("select count(p) from PhotoAnnonce p where p.annonce.id=:id")
    long compterPhotos(@Param("id") Long id);

    @Query("select a.id from Annonce a where a.statut = PUBLIEE and " + INCOMPATIBLE + " order by a.id")
    java.util.List<Long> trouverIncompatibles(Pageable limite);

    @Query("select a from Annonce a where a.bien.id = :bienId and a.statut = ma.ensaj.proptech.entity.StatutAnnonce.PUBLIEE and " + INCOMPATIBLE)
    java.util.List<Annonce> trouverPublieesIncompatiblesPourBien(@Param("bienId") Long bienId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Annonce a where a.id = :id")
    Optional<Annonce> verrouillerPourControle(@Param("id") Long id);

    @Query("select a from Annonce a where a.statut = PUBLIEE and not " + INCOMPATIBLE + """
             and (:ville is null or lower(a.bien.ville) = lower(:ville))
             and (:type is null or lower(a.bien.type) = lower(:type))
             and (:budget is null or a.loyer + a.charges <= :budget)
             and (:surface is null or a.bien.surface >= :surface)
             and (:date is null or (a.dateDisponibilite <= :date
                 and not exists (select d.id from Disponibilite d where d.bien = a.bien and d.bloquante = true
                     and d.debut <= :date and (d.fin is null or d.fin >= :date))
                 and not exists (select v.id from VersionContrat v where v.contrat.bien = a.bien
                     and v.contrat.statut in (ma.ensaj.proptech.entity.StatutContrat.SIGNE, ma.ensaj.proptech.entity.StatutContrat.ACTIF)
                     and v.statut = ma.ensaj.proptech.entity.StatutVersionContrat.VALIDEE
                     and v.dateDebut <= :date and v.dateFin >= :date)))
            """)
    Page<Annonce> catalogue(@Param("ville") String ville, @Param("type") String type,
            @Param("budget") java.math.BigDecimal budget, @Param("surface") java.math.BigDecimal surface,
            @Param("date") java.time.LocalDate date, Pageable pagination);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Annonce a where a.id=:id")
    Optional<Annonce> verrouillerParId(@Param("id") Long id);

    Optional<Annonce> findByIdAndAgent_IdAndStatut(Long id, Long agentId, StatutAnnonce statut);

    Optional<Annonce> findByIdAndAgent_Id(Long id, Long agentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Annonce a where a.id = :id and a.agent.id = :agentId")
    Optional<Annonce> verrouillerAnnonce(@Param("id") Long id, @Param("agentId") Long agentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Bien b where b.id = :id")
    Optional<Bien> verrouillerBien(@Param("id") Long id);

    boolean existsByBien_IdAndStatut(Long bienId, StatutAnnonce statut);

    @Query("select count(d) from Disponibilite d where d.bien.id = :bienId and d.bloquante = true "
            + "and d.debut <= :date and (d.fin is null or d.fin >= :date)")
    long compterPeriodesBloquantes(@Param("bienId") Long bienId, @Param("date") java.time.LocalDate date);

    @Query("select count(v) from VersionContrat v where v.contrat.bien.id = :bienId "
            + "and v.contrat.statut in (ma.ensaj.proptech.entity.StatutContrat.SIGNE, ma.ensaj.proptech.entity.StatutContrat.ACTIF) "
            + "and v.statut = ma.ensaj.proptech.entity.StatutVersionContrat.VALIDEE "
            + "and v.dateDebut <= :date and v.dateFin >= :date")
    long compterContratsBloquants(@Param("bienId") Long bienId, @Param("date") java.time.LocalDate date);

    default long compterIndisponibilites(Long bienId, java.time.LocalDate date) {
        if (date == null) {
            return 0L;
        }
        return compterPeriodesBloquantes(bienId, date) + compterContratsBloquants(bienId, date);
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Annonce a where a.id = :id and a.agent.id = :agentId and a.statut = :statut")
    Optional<Annonce> findPourModification(@Param("id") Long id, @Param("agentId") Long agentId,
                                          @Param("statut") StatutAnnonce statut);
}
