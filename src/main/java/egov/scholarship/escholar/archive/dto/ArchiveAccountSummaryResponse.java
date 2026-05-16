package egov.scholarship.escholar.archive.dto;

import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Role;

import java.time.LocalDateTime;

/**
 * Lightweight row DTO for the admin archive and recently-deleted accounts table.
 */
public record ArchiveAccountSummaryResponse(
        Long userId,
        String role,
        String name,
        String email,
        String avatarUrl,
        String state,
        LocalDateTime changedAt
) {
    public ArchiveAccountSummaryResponse(
            Long userId,
            Role role,
            String displayName,
            String email,
            String rawAvatarPath,
            DeleteStage deleteStage,
            LocalDateTime deletedAt,
            LocalDateTime updatedAt
    ) {
        this(
                userId,
                role != null ? role.name() : null,
                (displayName != null && !displayName.isBlank()) ? displayName.trim() : email,
                email,
                resolveAvatarUrl(userId, role, rawAvatarPath),
                deleteStage == DeleteStage.SOFT_DELETE ? "RECENTLY_DELETED" : "ARCHIVED",
                deleteStage == DeleteStage.SOFT_DELETE && deletedAt != null ? deletedAt : updatedAt
        );
    }

    private static String resolveAvatarUrl(Long userId, Role role, String rawAvatarPath) {
        if (rawAvatarPath == null || rawAvatarPath.isBlank()) {
            return null;
        }
        if (role == Role.PROVIDER) {
            return "/api/providers/" + userId + "/logo";
        }
        return rawAvatarPath;
    }
}
