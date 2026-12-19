package ma.ensaj.proptech.repository.jpa;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import ma.ensaj.proptech.entity.Equipement;

public interface EquipementRepository
        extends JpaRepository<Equipement, Long> {

    // Lister les équipements d'un bien
    Page<Equipement> findByBien_Id(
        Long bienId,
        Pageable pageable
    );

    // Rechercher un équipement appartenant à un bien
    Optional<Equipement> findByIdAndBien_Id(
        Long id,
        Long bienId
    );

    // Compter les équipements d'un bien
    long countByBien_Id(Long bienId);

    // Vérifier si un bien possède des équipements
    boolean existsByBien_Id(Long bienId);
}