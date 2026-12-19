package ma.ensaj.proptech.repository.jpa;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ma.ensaj.proptech.entity.Disponibilite;

public interface DisponibiliteRepository extends JpaRepository<Disponibilite, Long> {

    // 1. Lister les disponibilités d'un bien
    Page<Disponibilite> findByBien_Id(Long bienId, Pageable pageable);

    // 2. Rechercher une période appartenant à un bien
    Optional<Disponibilite> findByIdAndBien_Id(Long id, Long bienId);

    // 3. Rechercher les périodes qui se chevauchent
    @Query("""
        SELECT d FROM Disponibilite d
        WHERE d.bien.id = :bienId
        AND (:fin IS NULL OR d.debut <= :fin)
        AND (d.fin IS NULL OR d.fin >= :debut)
        ORDER BY d.debut ASC, d.id ASC
        """)
    List<Disponibilite> findChevauchements(
        @Param("bienId") Long bienId,
        @Param("debut") LocalDate debut,
        @Param("fin") LocalDate fin
    );

    // 4. Vérifier l'existence d'une période bloquante
    @Query("""
        SELECT COUNT(d) FROM Disponibilite d
        WHERE d.bien.id = :bienId
        AND d.bloquante = true
        AND (:fin IS NULL OR d.debut <= :fin)
        AND (d.fin IS NULL OR d.fin >= :debut)
        """)
    long countChevauchementsBloquants(
        @Param("bienId") Long bienId,
        @Param("debut") LocalDate debut,
        @Param("fin") LocalDate fin
    );

    // 5. Vérifier les chevauchements lors d'une modification
    @Query("""
        SELECT COUNT(d) FROM Disponibilite d
        WHERE d.bien.id = :bienId
        AND d.id <> :id
        AND d.bloquante = true
        AND (:fin IS NULL OR d.debut <= :fin)
        AND (d.fin IS NULL OR d.fin >= :debut)
        """)
    long countChevauchementsBloquantsHorsPeriode(
        @Param("bienId") Long bienId,
        @Param("id") Long id,
        @Param("debut") LocalDate debut,
        @Param("fin") LocalDate fin
    );
}
