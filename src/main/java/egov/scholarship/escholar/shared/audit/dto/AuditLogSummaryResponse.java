package egov.scholarship.escholar.shared.audit.dto;

import egov.scholarship.escholar.shared.enums.Role;

import java.time.LocalDateTime;

/**
 * Lightweight row DTO for the admin activity audit trail table.
 */
public record AuditLogSummaryResponse(
        Long id,
        String performedBy,
        String performedByEmail,
        String actorRole,
        String action,
        String entityType,
        Long entityId,
        String remarks,
        String ipAddress,
        LocalDateTime createdAt
) {
    public AuditLogSummaryResponse(
            Long id,
            String actorName,
            String actorEmail,
            Role actorRole,
            String action,
            String entityType,
            Long entityId,
            String remarks,
            String ipAddress,
            LocalDateTime createdAt
    ) {
        this(
                id,
                (actorName != null && !actorName.isBlank())
                        ? actorName.trim()
                        : ((actorEmail != null && !actorEmail.isBlank()) ? actorEmail : "System"),
                actorEmail,
                actorRole != null ? actorRole.name() : null,
                action,
                entityType,
                entityId,
                remarks,
                ipAddress,
                createdAt
        );
    }
}
