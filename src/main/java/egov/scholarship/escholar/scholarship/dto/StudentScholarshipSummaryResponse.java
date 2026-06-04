package egov.scholarship.escholar.scholarship.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Summary card payload for a scholarship shown in student browse and saved lists. */
public record StudentScholarshipSummaryResponse(
        Long id,
        String title,
        String description,
        String providerName,
        String organizationType,
        BigDecimal tuitionSubsidy,
        BigDecimal monthlyAllowance,
        BigDecimal bookAllowance,
        Boolean enforceMinGwa,
        BigDecimal minGwa,
        Integer slotsAvailable,
        long slotsLeft,
        LocalDate applicationStart,
        LocalDate applicationEnd,
        String yearLevel,
        List<String> targetCourses,
        List<String> prioritySectors,
        boolean eligible,
        int matchScore,
        List<String> matchReasons,
        List<String> ineligibleReasons,
        boolean saved,
        boolean applied
) {
}
