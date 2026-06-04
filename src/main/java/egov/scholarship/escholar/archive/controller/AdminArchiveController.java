package egov.scholarship.escholar.archive.controller;

import egov.scholarship.escholar.archive.dto.ArchiveAccountSummaryResponse;
import egov.scholarship.escholar.archive.dto.ArchiveStatsResponse;
import egov.scholarship.escholar.archive.service.AdminArchiveService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import egov.scholarship.escholar.shared.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Exposes archive summary stats and table endpoints for admins. */
@NullMarked
@RestController
@RequestMapping("/api/admin/archive")
@RequiredArgsConstructor
public class AdminArchiveController {

    private final AdminArchiveService adminArchiveService;

    /** Returns counts of archived and recently deleted accounts. */
    @GetMapping("/stats")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ArchiveStatsResponse>> getStats() {
        return ResponseEntity.ok(ApiResponse.ok(adminArchiveService.getStats()));
    }

    /** Returns a paginated table of archived and soft-deleted accounts. */
    @GetMapping("/table")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PageResponse<ArchiveAccountSummaryResponse>>> listArchiveTable(
            @RequestParam(value = "state", required = false) @Nullable String state,
            @RequestParam(value = "search", required = false) @Nullable String search,
            @PageableDefault(size = 6, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(PageResponse.from(adminArchiveService.listArchiveTable(state, search, pageable)))
        );
    }
}
