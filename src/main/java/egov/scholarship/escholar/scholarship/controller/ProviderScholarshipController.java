package egov.scholarship.escholar.scholarship.controller;

import egov.scholarship.escholar.scholarship.dto.CreateScholarshipRequest;
import egov.scholarship.escholar.scholarship.dto.ProviderScholarshipKpiResponse;
import egov.scholarship.escholar.scholarship.dto.ProviderScholarshipSummaryResponse;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse;
import egov.scholarship.escholar.scholarship.dto.UpdateScholarshipStatusRequest;
import egov.scholarship.escholar.scholarship.service.ProviderScholarshipService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Exposes scholarship program CRUD, KPI, status, and duplication endpoints for providers. */
@RestController
@RequestMapping("/api/provider/scholarships")
@PreAuthorize("hasRole('PROVIDER')")
@RequiredArgsConstructor
public class ProviderScholarshipController {

    private final ProviderScholarshipService providerScholarshipService;

    /** Returns scholarship KPIs for the signed-in provider. */
    @GetMapping("/kpis")
    public ResponseEntity<ApiResponse<ProviderScholarshipKpiResponse>> getKpis(
            Authentication authentication
    ) {
        return ResponseEntity.ok(ApiResponse.ok(providerScholarshipService.getKpis(authentication)));
    }

    /** Lists scholarship programs owned by the signed-in provider. */
    @GetMapping
    public ResponseEntity<ApiResponse<List<ProviderScholarshipSummaryResponse>>> listScholarships(
            Authentication authentication
    ) {
        return ResponseEntity.ok(ApiResponse.ok(providerScholarshipService.listScholarships(authentication)));
    }

    /** Returns full details of a scholarship owned by the signed-in provider. */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ScholarshipResponse>> getScholarship(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(ApiResponse.ok(providerScholarshipService.getScholarship(id, authentication)));
    }

    /** Creates a new scholarship program for the signed-in provider. */
    @PostMapping
    public ResponseEntity<ApiResponse<ScholarshipResponse>> createScholarship(
            @Valid @RequestBody CreateScholarshipRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ScholarshipResponse response = providerScholarshipService.createScholarship(
                request,
                authentication,
                httpRequest
        );
        String message = Boolean.TRUE.equals(request.publish())
                ? "Scholarship program published successfully."
                : "Scholarship draft saved successfully.";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(message, response));
    }

    /** Updates an existing scholarship program owned by the signed-in provider. */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ScholarshipResponse>> updateScholarship(
            @PathVariable Long id,
            @Valid @RequestBody CreateScholarshipRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ScholarshipResponse response = providerScholarshipService.updateScholarship(
                id,
                request,
                authentication,
                httpRequest
        );
        String message = Boolean.TRUE.equals(request.publish())
                ? "Scholarship program updated and published."
                : "Scholarship draft updated successfully.";
        return ResponseEntity.ok(ApiResponse.ok(message, response));
    }

    /** Changes the publication status of a scholarship program. */
    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<ProviderScholarshipSummaryResponse>> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateScholarshipStatusRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderScholarshipSummaryResponse updated = providerScholarshipService.updateStatus(
                id,
                request.status(),
                authentication,
                httpRequest
        );
        return ResponseEntity.ok(ApiResponse.ok("Scholarship status updated.", updated));
    }

    /** Creates a draft duplicate of an existing scholarship program. */
    @PostMapping("/{id}/duplicate")
    public ResponseEntity<ApiResponse<ProviderScholarshipSummaryResponse>> duplicateScholarship(
            @PathVariable Long id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderScholarshipSummaryResponse copy = providerScholarshipService.duplicateScholarship(
                id,
                authentication,
                httpRequest
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Scholarship duplicated as draft.", copy));
    }

    /** Soft-deletes a scholarship program owned by the signed-in provider. */
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteScholarship(
            @PathVariable Long id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        providerScholarshipService.deleteScholarship(id, authentication, httpRequest);
        return ResponseEntity.ok(ApiResponse.ok("Scholarship deleted successfully.", null));
    }
}
