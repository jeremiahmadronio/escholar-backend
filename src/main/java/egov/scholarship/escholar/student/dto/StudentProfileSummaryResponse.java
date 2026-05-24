package egov.scholarship.escholar.student.dto;

import java.math.BigDecimal;

public record StudentProfileSummaryResponse(
        String fullName,
        BigDecimal gpa,
        String school,
        String course,
        String yearLevel
) {
}
