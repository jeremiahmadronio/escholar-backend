package egov.scholarship.escholar.admin.controller;

import egov.scholarship.escholar.admin.dto.AdminDashboardOverviewResponse;
import egov.scholarship.escholar.admin.dto.AdminSystemHealthResponse;
import egov.scholarship.escholar.admin.service.AdminDashboardService;
import egov.scholarship.escholar.admin.service.AdminSystemHealthService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes overview metrics and system health endpoints for admins. */
@NullMarked
@RestController
@RequestMapping("/api/admin/dashboard")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;
    private final AdminSystemHealthService adminSystemHealthService;

    /** Returns dashboard account counts, recent users, and registration trends. */
    @GetMapping("/overview")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AdminDashboardOverviewResponse>> getOverview() {
        return ResponseEntity.ok(ApiResponse.ok(adminDashboardService.getOverview()));
    }

    /** Returns live database, storage, memory, and mail health status. */
    @GetMapping("/health")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AdminSystemHealthResponse>> getSystemHealth() {
        return ResponseEntity.ok(ApiResponse.ok(adminSystemHealthService.checkHealth()));
    }
}
