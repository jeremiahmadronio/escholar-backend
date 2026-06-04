package egov.scholarship.escholar.admin.service;

import egov.scholarship.escholar.admin.dto.AdminDashboardOverviewResponse;
import egov.scholarship.escholar.admin.dto.AdminDashboardOverviewResponse.DashboardCounts;
import egov.scholarship.escholar.admin.dto.AdminDashboardOverviewResponse.RecentAccountItem;
import egov.scholarship.escholar.admin.dto.AdminReportsOverviewResponse;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.shared.audit.dto.AuditLogSummaryResponse;
import egov.scholarship.escholar.shared.audit.repository.AuditLogRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Supplies live counts, recent registrations, recent audit logs, and 30-day trend for the admin dashboard.
 */
@Service
@RequiredArgsConstructor
public class AdminDashboardService {

    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final AdminReportsService adminReportsService;

    /** Returns counts, recent accounts, and 7-day trends for the admin dashboard. */
    @Transactional(readOnly = true)
    public AdminDashboardOverviewResponse getOverview() {
        DashboardCounts counts = userRepository.getDashboardCounts(
                Role.PROVIDER,
                Role.STUDENT,
                DeleteStage.NONE,
                DeleteStage.SOFT_DELETE,
                Status.ACTIVE,
                Status.ARCHIVE
        );

        List<RecentAccountItem> recentAccounts = userRepository.findRecentActiveAccounts(
                Role.PROVIDER,
                Role.STUDENT,
                DeleteStage.NONE,
                Status.ARCHIVE,
                PageRequest.of(0, 5)
        );

        List<AuditLogSummaryResponse> recentAuditLogs = auditLogRepository
                .findAuditLogTablePage(
                        false,
                        null,
                        false,
                        "",
                        PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "createdAt"))
                )
                .getContent();

        LocalDate today = LocalDate.now();
        AdminReportsOverviewResponse report15d = adminReportsService.getOverview(today.minusDays(14), today);

        return new AdminDashboardOverviewResponse(
                counts != null ? counts : new DashboardCounts(0, 0, 0, 0, 0, 0),
                recentAccounts,
                recentAuditLogs,
                report15d.userGrowthTrend(),
                report15d.rangeLabel()
        );
    }
}
