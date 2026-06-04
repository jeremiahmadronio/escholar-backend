package egov.scholarship.escholar.scholarship.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Full scholarship details returned to providers and admins. */
public record ScholarshipResponse(
        Long id,
        String title,
        String description,
        Integer slotsAvailable,
        LocalDate applicationStart,
        LocalDate applicationEnd,
        BigDecimal tuitionSubsidy,
        BigDecimal monthlyAllowance,
        BigDecimal bookAllowance,
        Boolean enforceMinGwa,
        BigDecimal minGwa,
        BigDecimal maxHouseholdIncome,
        String yearLevel,
        String residencyType,
        String status,
        LocalDateTime publishedAt,
        LocalDateTime createdAt,
        List<String> targetCourses,
        List<String> prioritySectors,
        List<RequirementResponse> requirements,
        List<EssayPromptResponse> essayPrompts
) {
    public record RequirementResponse(
            Long id,
            String docCode,
            String label,
            Boolean isCustom,
            Integer sortOrder
    ) {
    }

    public record EssayPromptResponse(
            Long id,
            String prompt,
            Integer maxWords,
            Integer sortOrder
    ) {
    }
}
