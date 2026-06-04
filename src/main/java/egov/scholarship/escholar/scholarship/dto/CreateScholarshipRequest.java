package egov.scholarship.escholar.scholarship.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Request payload for creating or updating a scholarship program. */
public record CreateScholarshipRequest(
        @NotBlank(message = "Program title is required.")
        @Size(max = 200, message = "Program title must not exceed 200 characters.")
        String title,

        @Size(max = 5000, message = "Description must not exceed 5000 characters.")
        String description,

        @Min(value = 1, message = "Slots available must be at least 1.")
        Integer slotsAvailable,

        LocalDate applicationStart,

        LocalDate applicationEnd,

        @DecimalMin(value = "0.00", message = "Tuition subsidy cannot be negative.")
        BigDecimal tuitionSubsidy,

        @DecimalMin(value = "0.00", message = "Monthly allowance cannot be negative.")
        BigDecimal monthlyAllowance,

        @DecimalMin(value = "0.00", message = "Book allowance cannot be negative.")
        BigDecimal bookAllowance,

        Boolean enforceMinGwa,

        @DecimalMin(value = "1.00", message = "Minimum GWA must be at least 1.00.")
        @DecimalMax(value = "5.00", message = "Minimum GWA must not exceed 5.00.")
        BigDecimal minGwa,

        @DecimalMin(value = "0.00", message = "Maximum household income cannot be negative.")
        BigDecimal maxHouseholdIncome,

        @Size(max = 30, message = "Year level must not exceed 30 characters.")
        String yearLevel,

        List<@Size(max = 100) String> targetCourses,

        List<@Size(max = 100) String> prioritySectors,

        @Valid
        List<RequirementItem> requirements,

        @Size(max = 5, message = "You can add at most 5 essay prompts.")
        List<@Size(max = 500, message = "Essay prompt must not exceed 500 characters.") String> essayPrompts,

        Boolean publish
) {
    public record RequirementItem(
            @Size(max = 50)
            String docCode,

            @NotBlank(message = "Requirement label is required.")
            @Size(max = 150, message = "Requirement label must not exceed 150 characters.")
            String label,

            Boolean isCustom
    ) {
    }
}
