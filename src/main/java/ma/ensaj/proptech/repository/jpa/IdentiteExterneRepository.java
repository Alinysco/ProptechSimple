package ma.ensaj.proptech.repository.jpa;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ma.ensaj.proptech.entity.IdentiteExterne;

public interface IdentiteExterneRepository extends JpaRepository<IdentiteExterne, Long> {

    @Query("""
        SELECT i FROM IdentiteExterne i
        JOIN FETCH i.utilisateur u
        JOIN FETCH u.role
        WHERE i.issuer = :issuer AND i.subject = :subject
        """)
    Optional<IdentiteExterne> findByIssuerAndSubject(
        @Param("issuer") String issuer,
        @Param("subject") String subject
    );
}
