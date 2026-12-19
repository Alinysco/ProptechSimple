package ma.ensaj.proptech.dto.response;

import java.time.LocalDateTime;

public record JournalAuditResponse(
    Long id,
    Long contratId,
    Long auteurId,
    String auteurEmail,
    String action,
    LocalDateTime dateAction,
    String details
) {}