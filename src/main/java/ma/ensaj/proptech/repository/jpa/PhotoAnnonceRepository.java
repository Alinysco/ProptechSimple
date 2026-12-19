package ma.ensaj.proptech.repository.jpa;

import java.util.*;
import ma.ensaj.proptech.entity.PhotoAnnonce;
import org.springframework.data.jpa.repository.*;

public interface PhotoAnnonceRepository extends JpaRepository<PhotoAnnonce, Long> {
    @EntityGraph(attributePaths = "document")
    List<PhotoAnnonce> findByAnnonce_IdOrderByRang(Long annonceId);

    List<PhotoAnnonce> findByAnnonce_IdInAndRang(Collection<Long> ids, int rang);

    Optional<PhotoAnnonce> findByIdAndAnnonce_Id(Long id, Long annonceId);
}
