package egov.scholarship.escholar.application.controller;

import egov.scholarship.escholar.application.dto.ApplicationMessageResponse;
import egov.scholarship.escholar.application.dto.ProviderApplicationDecisionRequest;
import egov.scholarship.escholar.application.dto.ProviderApplicationDetailResponse;
import egov.scholarship.escholar.application.dto.ProviderApplicationStatsResponse;
import egov.scholarship.escholar.application.dto.ProviderApplicationSummaryResponse;
import egov.scholarship.escholar.application.dto.ProviderScholarNoticeRequest;
import egov.scholarship.escholar.application.dto.ProviderScholarResponse;
import egov.scholarship.escholar.application.dto.SendApplicationMessageRequest;
import egov.scholarship.escholar.application.service.ProviderApplicationService;
import egov.scholarship.escholar.application.service.StudentApplicationService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/provider/applications")
@PreAuthorize("hasRole('PROVIDER')")
@RequiredArgsConstructor
public class ProviderApplicationController {

    private final ProviderApplicationService providerApplicationService;

    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<ProviderApplicationStatsResponse>> getPipelineStats(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(providerApplicationService.getPipelineStats(authentication.getName()))
        );
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ProviderApplicationSummaryResponse>>> listPipelineApplications(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(providerApplicationService.listPipelineApplications(authentication.getName()))
        );
    }

    @GetMapping("/{applicationId}")
    public ResponseEntity<ApiResponse<ProviderApplicationDetailResponse>> getApplicationDetails(
            @PathVariable Long applicationId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        providerApplicationService.getApplicationDetails(applicationId, authentication.getName())
                )
        );
    }

    @GetMapping("/{applicationId}/documents/{documentId}")
    public ResponseEntity<Resource> downloadApplicationDocument(
            @PathVariable Long applicationId,
            @PathVariable Long documentId,
            Authentication authentication
    ) {
        StudentApplicationService.DocumentDownload download = providerApplicationService.loadApplicationDocument(
                applicationId,
                documentId,
                authentication.getName()
        );
        return ResponseEntity.ok()
                .contentType(download.mediaType())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"" + download.filename().replace("\"", "") + "\""
                )
                .body(download.resource());
    }

    @PatchMapping("/{applicationId}/decision")
    public ResponseEntity<ApiResponse<ProviderApplicationSummaryResponse>> decideApplication(
            @PathVariable Long applicationId,
            @Valid @RequestBody ProviderApplicationDecisionRequest request,
            Authentication authentication
    ) {
        ProviderApplicationSummaryResponse updated = providerApplicationService.decideApplication(
                applicationId,
                authentication.getName(),
                request
        );
        return ResponseEntity.ok(ApiResponse.ok("Application decision saved.", updated));
    }

    @GetMapping("/scholars")
    public ResponseEntity<ApiResponse<List<ProviderScholarResponse>>> listActiveScholars(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(providerApplicationService.listActiveScholars(authentication.getName()))
        );
    }

    @PatchMapping("/{applicationId}/scholar-notice")
    public ResponseEntity<ApiResponse<ProviderScholarResponse>> sendScholarNotice(
            @PathVariable Long applicationId,
            @Valid @RequestBody ProviderScholarNoticeRequest request,
            Authentication authentication
    ) {
        ProviderScholarResponse updated = providerApplicationService.sendScholarNotice(
                applicationId,
                authentication.getName(),
                request
        );
        return ResponseEntity.ok(ApiResponse.ok("Coordination notice sent to scholar.", updated));
    }

    @GetMapping("/{applicationId}/messages")
    public ResponseEntity<ApiResponse<List<ApplicationMessageResponse>>> listMessages(
            @PathVariable Long applicationId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(providerApplicationService.listMessages(applicationId, authentication.getName()))
        );
    }

    @PostMapping("/{applicationId}/messages")
    public ResponseEntity<ApiResponse<ApplicationMessageResponse>> sendMessage(
            @PathVariable Long applicationId,
            @Valid @RequestBody SendApplicationMessageRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "Message sent.",
                        providerApplicationService.sendMessage(applicationId, authentication.getName(), request)
                )
        );
    }
}
