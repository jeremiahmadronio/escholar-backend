package egov.scholarship.escholar.admin.controller;

import egov.scholarship.escholar.admin.dto.AdminReportsOverviewResponse;
import egov.scholarship.escholar.admin.service.AdminReportsService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Exposes registration and application report endpoints for admins. */
@NullMarked
@RestController
@RequestMapping("/api/admin/reports")
@RequiredArgsConstructor
public class AdminReportsController {

    private final AdminReportsService adminReportsService;

    /** Returns report metrics and trend series for the requested date range. */
    @GetMapping("/overview")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AdminReportsOverviewResponse>> getOverview(
            @RequestParam(value = "startDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Nullable LocalDate startDate,
            @RequestParam(value = "endDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Nullable LocalDate endDate
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(adminReportsService.getOverview(startDate, endDate))
        );
    }
}
