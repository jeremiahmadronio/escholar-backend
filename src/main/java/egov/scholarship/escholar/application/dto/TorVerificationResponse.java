package egov.scholarship.escholar.application.dto;

import java.math.BigDecimal;
import java.util.List;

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
