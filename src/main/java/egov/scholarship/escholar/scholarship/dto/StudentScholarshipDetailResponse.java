package egov.scholarship.escholar.scholarship.dto;

import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse.EssayPromptResponse;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse.RequirementResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record StudentScholarshipDetailResponse(
        Long id,
        String title,
        String description,
        String providerName,
        String organizationType,
        String providerWebsite,
        BigDecimal tuitionSubsidy,
        BigDecimal monthlyAllowance,
        BigDecimal bookAllowance,
        Boolean enforceMinGwa,
        BigDecimal minGwa,
        BigDecimal maxHouseholdIncome,
        Integer slotsAvailable,
        long slotsLeft,
        LocalDate applicationStart,
        LocalDate applicationEnd,
        String yearLevel,
        String residencyType,
        List<String> targetCourses,
        List<String> prioritySectors,
        List<RequirementResponse> requirements,
        List<EssayPromptResponse> essayPrompts,
        boolean eligible,
        int matchScore,
        List<String> matchReasons,
        List<String> ineligibleReasons,
        boolean saved,
        boolean applied
) {
}
