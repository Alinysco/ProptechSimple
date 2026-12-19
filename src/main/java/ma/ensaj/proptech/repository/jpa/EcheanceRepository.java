package ma.ensaj.proptech.repository.jpa;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.StatutContrat;

public interface EcheanceRepository extends JpaRepository<Echeance, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Echeance e WHERE e.id = :id")
    Optional<Echeance> findByIdForUpdate(@Param("id") Long id);

    List<Echeance> findByContrat_IdOrderByPeriodeAsc(Long contratId);

    Optional<Echeance> findByContrat_IdAndPeriode(Long contratId, String periode);

    boolean existsByContrat_IdAndPeriode(Long contratId, String periode);

    @Query("SELECT e.periode FROM Echeance e WHERE e.contrat.id = :contratId")
    Set<String> findPeriodesByContratId(@Param("contratId") Long contratId);

    @Query("""
        SELECT e FROM Echeance e
        WHERE (:contratId IS NULL OR e.contrat.id = :contratId)
          AND (:locataireId IS NULL OR e.contrat.locataire.id = :locataireId)
          AND (:proprietaireId IS NULL OR e.contrat.bien.proprietaire.id = :proprietaireId)
        """)
    Page<Echeance> findPourConsultation(
        @Param("contratId") Long contratId,
        @Param("locataireId") Long locataireId,
        @Param("proprietaireId") Long proprietaireId,
        Pageable pageable
    );

    @Query("""
        SELECT e FROM Echeance e
        JOIN FETCH e.contrat c
        JOIN FETCH c.bien b
        WHERE e.dateLimite BETWEEN :debut AND :fin
          AND c.statut IN :statuts
          AND b.actif = true
          AND (:proprietaireId IS NULL OR b.proprietaire.id = :proprietaireId)
        ORDER BY e.dateLimite ASC
        """)
    List<Echeance> findPourReporting(
        @Param("proprietaireId") Long proprietaireId,
        @Param("debut") LocalDate debut,
        @Param("fin") LocalDate fin,
        @Param("statuts") Collection<StatutContrat> statuts
    );
}