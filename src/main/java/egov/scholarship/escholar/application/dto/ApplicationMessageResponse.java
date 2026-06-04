package egov.scholarship.escholar.application.dto;

import java.time.LocalDateTime;

/** Message item returned in the student and provider grant coordination thread. */
public record ApplicationMessageResponse(
        Long id,
        Long senderUserId,
        String senderRole,
        String senderName,
        String senderAvatarUrl,
        String messageText,
        LocalDateTime createdAt
) {
}
