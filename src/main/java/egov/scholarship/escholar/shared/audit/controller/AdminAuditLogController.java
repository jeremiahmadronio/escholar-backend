package egov.scholarship.escholar.shared.audit.controller;

import egov.scholarship.escholar.shared.audit.dto.AuditLogSummaryResponse;
import egov.scholarship.escholar.shared.audit.service.AuditLogService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import egov.scholarship.escholar.shared.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/** Exposes audit log table and CSV export endpoints for admins. */
@NullMarked
@RestController
@RequestMapping("/api/admin/audit-logs")
@RequiredArgsConstructor
public class AdminAuditLogController {

    private final AuditLogService auditLogService;

    /** Returns a paginated list of audit log entries filtered by search and role. */
    @GetMapping("/table")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PageResponse<AuditLogSummaryResponse>>> listAuditLogTable(
            @RequestParam(value = "search", required = false) @Nullable String search,
            @RequestParam(value = "role", required = false) @Nullable String role,
            @PageableDefault(size = 6, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(PageResponse.from(auditLogService.listAuditLogTable(search, role, pageable)))
        );
    }

    /** Exports filtered audit log entries as a downloadable CSV file. */
    @GetMapping("/export")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> exportAuditLogs(
            @RequestParam(value = "search", required = false) @Nullable String search,
            @RequestParam(value = "role", required = false) @Nullable String role
    ) {
        String csv = auditLogService.exportAuditLogsCsv(search, role);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"audit-logs.csv\"")
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }
}
