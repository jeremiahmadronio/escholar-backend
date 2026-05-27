package egov.scholarship.escholar.application.dto;

import java.time.LocalDateTime;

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
