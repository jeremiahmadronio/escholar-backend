package egov.scholarship.escholar.application.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Table row summary of a student's scholarship application. */
public record StudentApplicationSummaryResponse(
        Long id,
        String referenceCode,
        Long scholarshipId,
        String scholarshipTitle,
        String providerName,
        BigDecimal monthlyAllowance,
        BigDecimal tuitionSubsidy,
        LocalDateTime submittedAt,
        String status,
        String matchPriority,
        String gwaCheckStatus,
        String gwaCheckNotes,
        String reviewRemarks
) {
}
