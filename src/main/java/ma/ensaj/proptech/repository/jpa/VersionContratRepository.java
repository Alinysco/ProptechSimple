package ma.ensaj.proptech.repository.jpa;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutVersionContrat;
import ma.ensaj.proptech.entity.VersionContrat;

public interface VersionContratRepository extends JpaRepository<VersionContrat, Long> {

    List<VersionContrat> findByContrat_IdOrderByNumeroAsc(Long contratId);

    Optional<VersionContrat> findByContrat_IdAndStatut(Long contratId, StatutVersionContrat statut);

    Optional<VersionContrat> findTopByContrat_IdOrderByNumeroDesc(Long contratId);

    @Query("""
        SELECT v FROM VersionContrat v
        JOIN FETCH v.contrat c
        WHERE c.bien.id = :bienId
          AND c.statut IN :statutsBloquants
          AND v.statut = :statutVersion
        """)
    List<VersionContrat> findVersionsActivesPourBien(
        @Param("bienId") Long bienId,
        @Param("statutsBloquants") Collection<StatutContrat> statutsBloquants,
        @Param("statutVersion") StatutVersionContrat statutVersion
    );

    @Query("""
        SELECT DISTINCT b.id FROM VersionContrat v
        JOIN v.contrat c
        JOIN c.bien b
        WHERE c.statut IN :statuts
          AND v.statut = :statutVersion
          AND v.dateDebut <= :fin
          AND v.dateFin >= :debut
          AND b.actif = true
          AND (:proprietaireId IS NULL OR b.proprietaire.id = :proprietaireId)
        """)
    List<Long> findBiensOccupesIds(
        @Param("proprietaireId") Long proprietaireId,
        @Param("debut") LocalDate debut,
        @Param("fin") LocalDate fin,
        @Param("statuts") Collection<StatutContrat> statuts,
        @Param("statutVersion") StatutVersionContrat statutVersion
    );

    @Query("""
        SELECT COUNT(v) FROM VersionContrat v
        WHERE v.contrat.bien.id = :bienId
          AND v.contrat.statut IN :statutsBloquants
          AND v.statut = :statutVersion
          AND (:fin IS NULL OR v.dateDebut <= :fin)
          AND v.dateFin >= :debut
        """)
    long countChevauchementsActifs(
        @Param("bienId") Long bienId,
        @Param("debut") LocalDate debut,
        @Param("fin") LocalDate fin,
        @Param("statutsBloquants") Collection<StatutContrat> statutsBloquants,
        @Param("statutVersion") StatutVersionContrat statutVersion
    );
}