package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.Intervention;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface InterventionRepository
        extends JpaRepository<Intervention, Long> {

    List<Intervention> findByPrestataireIdOrderByIdDesc(Long prestataireId);

    List<Intervention> findByIncident_Bien_Proprietaire_IdOrderByIdDesc(Long proprietaireId);

    List<Intervention> findAllByOrderByIdDesc();

    List<Intervention> findByIncidentIdOrderByIdDesc(Long incidentId);

    boolean existsByIncidentIdAndPrestataireId(Long incidentId, Long prestataireId);

    long countByIncidentIdAndStatutNot(Long incidentId, String statut);

    boolean existsByIncident_Bien_IdAndStatutNotIn(Long bienId, Collection<String> statuts);

    @Query("""
        SELECT i FROM Intervention i
        JOIN FETCH i.incident inc
        JOIN FETCH inc.bien b
        WHERE b.actif = true
          AND (:proprietaireId IS NULL OR b.proprietaire.id = :proprietaireId)
        """)
    List<Intervention> findPourReporting(@Param("proprietaireId") Long proprietaireId);
}