package egov.scholarship.escholar.application.dto;

import java.math.BigDecimal;
import java.util.List;

/** Result of extracting and matching a student's uploaded TOR against profile and cutoff rules. */
public record TorVerificationResponse(
        boolean readable,
        boolean eligibleToSubmit,
        String matchPriority,
        String statusMessage,
        String extractedName,
        BigDecimal extractedGwa,
        String extractedSchool,
        String extractedCourse,
        String extractedYearLevel,
        List<String> mismatchNotes
) {
}
