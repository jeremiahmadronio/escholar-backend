package egov.scholarship.escholar.application.dto;

import java.time.LocalDateTime;

/** Confirmation payload returned after a student submits an application. */
public record StudentApplicationSubmitResponse(
        Long id,
        String status,
        LocalDateTime submittedAt
) {
}
