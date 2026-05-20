package egov.scholarship.escholar.scholarship.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record ProviderScholarshipSummaryResponse(
        Long id,
        String title,
        String status,
        Integer slotsAvailable,
        long filledSlots,
        long applicantCount,
        LocalDate applicationStart,
        LocalDate applicationEnd,
        String yearLevel,
        List<String> targetCourses,
        LocalDateTime createdAt
) {
}
