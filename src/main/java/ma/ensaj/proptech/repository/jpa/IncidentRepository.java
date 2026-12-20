package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.Incident;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IncidentRepository
        extends JpaRepository<Incident, Long> {

    List<Incident> findByLocataireIdOrderByDateSignalementDesc(Long locataireId);

    List<Incident> findByBien_Proprietaire_IdOrderByDateSignalementDesc(Long proprietaireId);

    List<Incident> findAllByOrderByDateSignalementDesc();

    boolean existsByBien_IdAndStatutNot(Long bienId, String statut);
}