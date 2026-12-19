package ma.ensaj.proptech.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import ma.ensaj.proptech.entity.ContexteDocument;
import ma.ensaj.proptech.entity.Document;

public interface DocumentRepository extends JpaRepository<Document, Long> {

    long countByContexte(ContexteDocument contexte);

    Page<Document> findByBien_IdAndContexte(Long bienId, ContexteDocument contexte, Pageable pageable);

    Optional<Document> findByIdAndBien_IdAndContexte(Long id, Long bienId, ContexteDocument contexte);

    List<Document> findByCandidatureIdAndContexteOrderById(Long candidatureId, ContexteDocument contexte);

    Optional<Document> findByIdAndCandidatureIdAndContexte(Long id, Long candidatureId, ContexteDocument contexte);

    Optional<Document> findByCleStockage(String cleStockage);

    boolean existsByCleStockage(String cleStockage);

    long countByBien_IdAndContexte(Long bienId, ContexteDocument contexte);

    boolean existsByBien_IdAndContexte(Long bienId, ContexteDocument contexte);
}
