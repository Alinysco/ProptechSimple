package ma.ensaj.proptech.repository.jpa;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.StatutContrat;

public interface ContratRepository extends JpaRepository<Contrat, Long> {

    Optional<Contrat> findByReference(String reference);

    boolean existsByReference(String reference);

    boolean existsByCandidatureId(Long candidatureId);

    boolean existsByBien_IdAndStatutIn(Long bienId, Collection<StatutContrat> statuts);

    boolean existsByLocataire_IdAndBien_IdAndStatut(Long locataireId, Long bienId, StatutContrat statut);

    @Query("SELECT DISTINCT c.bien FROM Contrat c WHERE c.locataire.id = :locataireId AND c.statut = :statut AND c.bien.actif = true")
    List<Bien> biensDuLocataire(@Param("locataireId") Long locataireId, @Param("statut") StatutContrat statut);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Contrat c WHERE c.id = :id")
    Optional<Contrat> findByIdForUpdate(@Param("id") Long id);

    @Query("""
        SELECT c FROM Contrat c
        WHERE (:statut IS NULL OR c.statut = :statut)
          AND (:bienId IS NULL OR c.bien.id = :bienId)
          AND (:locataireId IS NULL OR c.locataire.id = :locataireId)
          AND (:proprietaireId IS NULL OR c.bien.proprietaire.id = :proprietaireId)
        """)
    Page<Contrat> findPourConsultation(
        @Param("statut") StatutContrat statut,
        @Param("bienId") Long bienId,
        @Param("locataireId") Long locataireId,
        @Param("proprietaireId") Long proprietaireId,
        Pageable pageable
    );
}