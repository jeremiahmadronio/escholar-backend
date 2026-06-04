package egov.scholarship.escholar.application.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Approved scholar row with submitted contact and coordination status for providers. */
public record ProviderScholarResponse(
        Long id,
        String referenceCode,
        Long scholarshipId,
        String scholarshipTitle,
        Long studentId,
        String studentName,
        String studentEmail,
        String profileContactNo,
        String school,
        String course,
        String yearLevel,
        BigDecimal monthlyAllowance,
        BigDecimal tuitionSubsidy,
        LocalDateTime approvedAt,
        String providerNotice,
        LocalDateTime providerNoticeSentAt,
        String scholarContactNumber,
        String scholarContactChannel,
        String scholarContactNotes,
        LocalDateTime scholarContactSubmittedAt
) {
}
