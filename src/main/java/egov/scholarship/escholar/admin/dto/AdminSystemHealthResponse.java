package egov.scholarship.escholar.admin.dto;

import java.time.LocalDateTime;

/**
 * Real-time backend health diagnostics for the admin dashboard.
 */
public record AdminSystemHealthResponse(
        String overallStatus,
        LocalDateTime checkedAt,
        ComponentCheck database,
        StorageCheck storage,
        MemoryCheck memory,
        boolean mailConfigured,
        long uptimeSeconds
) {
    public record ComponentCheck(
            String status,
            long latencyMs,
            String detail
    ) {
    }

    public record StorageCheck(
            String status,
            long freeSpaceMb,
            long totalSpaceMb,
            String detail
    ) {
    }

    public record MemoryCheck(
            long usedMb,
            long maxMb,
            double usagePercent
    ) {
    }
}
