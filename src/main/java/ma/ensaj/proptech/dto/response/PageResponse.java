package ma.ensaj.proptech.dto.response;

import org.springframework.data.domain.Page;
import java.util.List;

/** Stable API shape, not the framework's PageImpl serialization. */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
    public static <T> PageResponse<T> from(Page<T> value) {
        return new PageResponse<>(value.getContent(), value.getNumber(), value.getSize(),
                value.getTotalElements(), value.getTotalPages());
    }
}
