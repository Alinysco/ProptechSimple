package ma.ensaj.proptech.repository.jpa;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import ma.ensaj.proptech.entity.Paiement;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutPaiement;

public interface PaiementRepository extends JpaRepository<Paiement, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Paiement p WHERE p.id = :id")
    Optional<Paiement> findByIdForUpdate(@Param("id") Long id);

    List<Paiement> findByEcheance_IdOrderByDateVersementAsc(Long echeanceId);

    List<Paiement> findByEcheance_IdAndStatut(Long echeanceId, StatutPaiement statut);

    Optional<Paiement> findByReferenceExterne(String referenceExterne);

    boolean existsByReferenceExterne(String referenceExterne);

    boolean existsByEcheance_IdAndStatutIn(Long echeanceId, Collection<StatutPaiement> statuts);

    @Query("""
        SELECT p FROM Paiement p
        JOIN FETCH p.echeance e
        JOIN FETCH e.contrat c
        JOIN FETCH c.bien b
        WHERE e.dateLimite BETWEEN :debut AND :fin
          AND c.statut IN :statuts
          AND b.actif = true
          AND (:proprietaireId IS NULL OR b.proprietaire.id = :proprietaireId)
        """)
    List<Paiement> findPourReporting(
        @Param("proprietaireId") Long proprietaireId,
        @Param("debut") LocalDate debut,
        @Param("fin") LocalDate fin,
        @Param("statuts") Collection<StatutContrat> statuts
    );
}