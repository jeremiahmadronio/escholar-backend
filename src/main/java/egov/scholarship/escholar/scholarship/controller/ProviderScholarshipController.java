package egov.scholarship.escholar.scholarship.controller;

import egov.scholarship.escholar.scholarship.dto.CreateScholarshipRequest;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse;
import egov.scholarship.escholar.scholarship.service.ProviderScholarshipService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/provider/scholarships")
@RequiredArgsConstructor
public class ProviderScholarshipController {

    private final ProviderScholarshipService providerScholarshipService;

    @PostMapping
    @PreAuthorize("hasRole('PROVIDER')")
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
}
