package egov.scholarship.escholar.application.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Full applicant, TOR verification, document, and essay details for provider review. */
public record ProviderApplicationDetailResponse(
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
        String status,
        LocalDateTime submittedAt,
        LocalDateTime reviewedAt,
        String reviewRemarks,
        String providerNotice,
        LocalDateTime providerNoticeSentAt,
        String scholarContactNumber,
        String scholarContactChannel,
        String scholarContactNotes,
        LocalDateTime scholarContactSubmittedAt,
        String profileContactNo,
        BigDecimal studentGwa,
        BigDecimal extractedGwa,
        String extractedName,
        String extractedSchool,
        String extractedCourse,
        String extractedYearLevel,
        String matchPriority,
        String gwaCheckStatus,
        String gwaCheckNotes,
        List<StudentApplicationDetailResponse.DocumentItem> documents,
        List<StudentApplicationDetailResponse.EssayAnswerItem> essays
) {
}
