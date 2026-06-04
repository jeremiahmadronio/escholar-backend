package egov.scholarship.escholar.student.dto;

import java.math.BigDecimal;

/** Summary of a student's academic and identity details for display on forms. */
public record StudentProfileSummaryResponse(
        String fullName,
        BigDecimal gpa,
        String school,
        String course,
        String yearLevel
) {
}
