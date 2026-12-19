package ma.ensaj.proptech.repository.jpa;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import ma.ensaj.proptech.entity.JournalAudit;

public interface JournalAuditRepository extends JpaRepository<JournalAudit, Long> {

    List<JournalAudit> findByContrat_IdOrderByDateActionDesc(Long contratId);

    Page<JournalAudit> findByContrat_IdOrderByDateActionDesc(Long contratId, Pageable pageable);
}