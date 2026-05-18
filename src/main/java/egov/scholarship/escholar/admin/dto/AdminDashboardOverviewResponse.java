package egov.scholarship.escholar.admin.dto;

import egov.scholarship.escholar.admin.dto.AdminReportsOverviewResponse.UserGrowthTrendPoint;
import egov.scholarship.escholar.shared.audit.dto.AuditLogSummaryResponse;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Aggregated overview payload for the admin dashboard.
 */
public record AdminDashboardOverviewResponse(
        DashboardCounts counts,
        List<RecentAccountItem> recentAccounts,
        List<AuditLogSummaryResponse> recentAuditLogs,
        List<UserGrowthTrendPoint> last15DaysTrend,
        String trendRangeLabel
) {
    public record DashboardCounts(
            long totalProviders,
            long activeProviders,
            long totalStudents,
            long activeStudents,
            long archivedAccounts,
            long recentlyDeletedAccounts
    ) {
    }

    public record RecentAccountItem(
            Long userId,
            String role,
            String name,
            String email,
            String avatarUrl,
            String status,
            LocalDateTime createdAt
    ) {
        public RecentAccountItem(
                Long userId,
                Role role,
                String displayName,
                String email,
                String rawAvatarPath,
                Status status,
                LocalDateTime createdAt
        ) {
            this(
                    userId,
                    role != null ? role.name() : null,
                    (displayName != null && !displayName.isBlank()) ? displayName.trim() : email,
                    email,
                    resolveAvatarUrl(userId, role, rawAvatarPath),
                    status != null ? status.name() : null,
                    createdAt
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
}
