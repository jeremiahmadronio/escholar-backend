package egov.scholarship.escholar.admin.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Response payload for the admin reports overview (user KPIs and registration trend).
 */
public record AdminReportsOverviewResponse(
        LocalDate startDate,
        LocalDate endDate,
        String granularity,
        String rangeLabel,
        Kpis kpis,
        List<UserGrowthTrendPoint> userGrowthTrend
) {
    public record Kpis(
            long newUsers,
            long newStudents,
            long newProviders,
            long totalActiveUsers
    ) {
    }

    public record UserGrowthTrendPoint(
            String key,
            String label,
            long students,
            long providers,
            long total
    ) {
    }
}
