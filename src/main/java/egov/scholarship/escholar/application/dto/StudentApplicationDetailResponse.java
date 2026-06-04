package egov.scholarship.escholar.application.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Full application status, TOR check, documents, essays, and coordination details for students. */
public record StudentApplicationDetailResponse(
        Long id,
        String referenceCode,
        Long scholarshipId,
        String scholarshipTitle,
        String scholarshipDescription,
        String providerName,
        BigDecimal monthlyAllowance,
        BigDecimal tuitionSubsidy,
        BigDecimal bookAllowance,
        LocalDate applicationEnd,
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
        String studentEmail,
        BigDecimal studentGwa,
        BigDecimal extractedGwa,
        String extractedName,
        String extractedSchool,
        String extractedCourse,
        String extractedYearLevel,
        String matchPriority,
        String gwaCheckStatus,
        String gwaCheckNotes,
        List<DocumentItem> documents,
        List<EssayAnswerItem> essays
) {
    public record DocumentItem(
            Long id,
            String docCategory,
            String requirementLabel,
            String originalFilename,
            String mimeType,
            Long fileSizeBytes,
            LocalDateTime uploadedAt
    ) {
    }

    public record EssayAnswerItem(
            Long id,
            String prompt,
            Integer maxWords,
            String answerText,
            Integer wordCount
    ) {
    }
}
