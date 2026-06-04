package egov.scholarship.escholar.scholarship.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Table row summary of a scholarship program for provider and admin views. */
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
