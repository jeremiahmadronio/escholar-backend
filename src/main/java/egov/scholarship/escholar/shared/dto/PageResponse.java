package egov.scholarship.escholar.shared.dto;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Stable pagination envelope that avoids Spring Data PageImpl serialization warnings
 * while preserving the flat page metadata expected by the frontend.
 */
public record PageResponse<T>(
        List<T> content,
        int number,
        int size,
        long totalElements,
        int totalPages
) {
    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
