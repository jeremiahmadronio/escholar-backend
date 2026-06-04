package egov.scholarship.escholar.application.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Table row summary of a submitted application in the provider pipeline. */
public record ProviderApplicationSummaryResponse(
        Long id,
        String referenceCode,
        Long scholarshipId,
        String scholarshipTitle,
        Long studentId,
        String studentName,
        String studentEmail,
        String school,
        String course,
        String yearLevel,
        BigDecimal studentGwa,
        BigDecimal extractedGwa,
        LocalDateTime submittedAt,
        String status,
        String matchPriority,
        String gwaCheckStatus,
        String gwaCheckNotes
) {
}
