package egov.scholarship.escholar.application.dto;

import java.time.LocalDateTime;

public record StudentApplicationSubmitResponse(
        Long id,
        String status,
        LocalDateTime submittedAt
) {
}
