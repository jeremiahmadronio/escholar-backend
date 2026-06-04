package egov.scholarship.escholar.provider.controller;

import egov.scholarship.escholar.provider.dto.AccountStatusRemarksRequest;
import egov.scholarship.escholar.provider.dto.CreateProviderRequest;
import egov.scholarship.escholar.provider.dto.LockProviderRequest;
import egov.scholarship.escholar.provider.dto.ProviderResponse;
import egov.scholarship.escholar.provider.dto.ProviderResponse.ProviderDocumentResponse;
import egov.scholarship.escholar.provider.dto.ProviderSummaryResponse;
import egov.scholarship.escholar.provider.dto.UpdateProviderRequest;
import egov.scholarship.escholar.provider.service.ProviderAccountStatusService;
import egov.scholarship.escholar.provider.service.ProviderFileService;
import egov.scholarship.escholar.provider.service.ProviderFileService.DocumentDownload;
import egov.scholarship.escholar.provider.service.ProviderFileService.LogoDownload;
import egov.scholarship.escholar.provider.service.ProviderService;
import egov.scholarship.escholar.scholarship.dto.ProviderScholarshipSummaryResponse;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse;
import egov.scholarship.escholar.scholarship.service.ProviderScholarshipService;
import egov.scholarship.escholar.shared.audit.dto.AuditLogSummaryResponse;
import egov.scholarship.escholar.shared.audit.service.AuditLogService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import egov.scholarship.escholar.shared.dto.PageResponse;
import egov.scholarship.escholar.shared.enums.DocType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

/** Exposes provider account, document, logo, scholarship, and activity endpoints for admins and providers. */
@NullMarked
@RestController
@RequestMapping("/api/providers")
@RequiredArgsConstructor
public class ProviderController {

    private final ProviderService providerService;
    private final ProviderAccountStatusService providerAccountStatusService;
    private final ProviderFileService providerFileService;
    private final ProviderScholarshipService providerScholarshipService;
    private final AuditLogService auditLogService;

    /** Creates a new provider account and emails temporary credentials. */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ProviderResponse>> createProvider(
            @Valid @RequestBody CreateProviderRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderResponse response = providerService.createProvider(request, authentication, httpRequest);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Provider account created successfully.", response));
    }

    /** Returns a paginated list of active provider accounts. */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PageResponse<ProviderResponse>>> listProviders(
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(ApiResponse.ok(PageResponse.from(providerService.listProviders(pageable))));
    }

    /** Returns a paginated summary table of provider accounts. */
    @GetMapping("/table")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PageResponse<ProviderSummaryResponse>>> listProviderTable(
            @RequestParam(value = "search", required = false) @Nullable String search,
            @RequestParam(value = "status", required = false) @Nullable String status,
            @PageableDefault(size = 6, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(ApiResponse.ok(PageResponse.from(providerService.listProviderTable(search, status, pageable))));
    }

    /** Returns detailed profile and document info for a provider. */
    @GetMapping("/{providerId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROVIDER')")
    public ResponseEntity<ApiResponse<ProviderResponse>> getProvider(
            @PathVariable Long providerId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(ApiResponse.ok(providerService.getProvider(providerId, authentication)));
    }

    /** Updates a provider organization's profile details. */
    @PutMapping("/{providerId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROVIDER')")
    public ResponseEntity<ApiResponse<ProviderResponse>> updateProvider(
            @PathVariable Long providerId,
            @Valid @RequestBody UpdateProviderRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderResponse response = providerService.updateProvider(providerId, request, authentication, httpRequest);
        return ResponseEntity.ok(ApiResponse.ok("Provider account updated successfully.", response));
    }

    /** Locks or unlocks a provider account. */
    @PatchMapping("/{providerId}/lock")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ProviderResponse>> lockProvider(
            @PathVariable Long providerId,
            @Valid @RequestBody(required = false) @Nullable LockProviderRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderResponse response = providerAccountStatusService.lockProvider(providerId, request, authentication, httpRequest);
        return ResponseEntity.ok(ApiResponse.ok("Provider account locked.", response));
    }

    /** Archives a provider account. */
    @PatchMapping("/{providerId}/archive")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ProviderResponse>> archiveProvider(
            @PathVariable Long providerId,
            @Valid @RequestBody(required = false) @Nullable AccountStatusRemarksRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderResponse response = providerAccountStatusService.archiveProvider(providerId, request, authentication, httpRequest);
        return ResponseEntity.ok(ApiResponse.ok("Provider account archived.", response));
    }

    /** Soft-deletes a provider account. */
    @DeleteMapping("/{providerId}/temporary")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ProviderResponse>> temporaryDeleteProvider(
            @PathVariable Long providerId,
            @Valid @RequestBody(required = false) @Nullable AccountStatusRemarksRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderResponse response = providerAccountStatusService.temporaryDeleteProvider(providerId, request, authentication, httpRequest);
        return ResponseEntity.ok(ApiResponse.ok("Provider account temporarily deleted.", response));
    }

    /** Permanently deletes a provider account. */
    @DeleteMapping("/{providerId}/permanent")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ProviderResponse>> permanentDeleteProvider(
            @PathVariable Long providerId,
            @Valid @RequestBody(required = false) @Nullable AccountStatusRemarksRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderResponse response = providerAccountStatusService.permanentDeleteProvider(providerId, request, authentication, httpRequest);
        return ResponseEntity.ok(ApiResponse.ok("Provider account permanently deleted.", response));
    }

    /** Restores an archived or soft-deleted provider account. */
    @PatchMapping("/{providerId}/restore")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ProviderResponse>> restoreProvider(
            @PathVariable Long providerId,
            @Valid @RequestBody(required = false) @Nullable AccountStatusRemarksRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderResponse response = providerAccountStatusService.restoreProvider(providerId, request, authentication, httpRequest);
        return ResponseEntity.ok(ApiResponse.ok("Provider account restored.", response));
    }

    /** Uploads a verification document for a provider. */
    @PostMapping(value = "/{providerId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'PROVIDER')")
    public ResponseEntity<ApiResponse<ProviderDocumentResponse>> uploadDocument(
            @PathVariable Long providerId,
            @RequestParam("docType") DocType docType,
            @RequestParam(value = "expiresAt", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @Nullable LocalDate expiresAt,
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) {
        ProviderDocumentResponse response = providerFileService.uploadDocument(
                providerId, docType, expiresAt, file, authentication
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Document uploaded successfully.", response));
    }

    /** Downloads a provider's verification document. */
    @GetMapping("/{providerId}/documents/{docId}/download")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROVIDER')")
    public ResponseEntity<Resource> downloadDocument(
            @PathVariable Long providerId,
            @PathVariable Long docId,
            Authentication authentication
    ) {
        DocumentDownload download = providerFileService.loadDocument(providerId, docId, authentication);
        MediaType mediaType = (download.mimeType() != null && !download.mimeType().isBlank())
                ? MediaType.parseMediaType(download.mimeType())
                : MediaType.APPLICATION_OCTET_STREAM;

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + download.originalFilename() + "\"")
                .body(download.resource());
    }

    /** Soft-deletes a provider's verification document. */
    @DeleteMapping("/{providerId}/documents/{docId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROVIDER')")
    public ResponseEntity<ApiResponse<Void>> deleteDocument(
            @PathVariable Long providerId,
            @PathVariable Long docId,
            Authentication authentication
    ) {
        providerFileService.deleteDocument(providerId, docId, authentication);
        return ResponseEntity.ok(ApiResponse.okMessage("Document deleted successfully."));
    }

    /** Uploads and replaces a provider's organization logo. */
    @PostMapping(value = "/{providerId}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'PROVIDER')")
    public ResponseEntity<ApiResponse<ProviderResponse>> uploadLogo(
            @PathVariable Long providerId,
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) {
        ProviderResponse response = providerFileService.uploadLogo(providerId, file, authentication);
        return ResponseEntity.ok(ApiResponse.ok("Provider logo updated successfully.", response));
    }

    /** Serves a provider's stored organization logo. */
    @GetMapping("/{providerId}/logo")
    public ResponseEntity<Resource> getLogo(@PathVariable Long providerId) {
        LogoDownload logo = providerFileService.loadLogo(providerId);
        return ResponseEntity.ok()
                .contentType(logo.mediaType())
                .body(logo.resource());
    }

    /** Lists scholarship programs created by a provider for admin review. */
    @GetMapping("/{providerId}/scholarships")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ProviderScholarshipSummaryResponse>>> listProviderScholarships(
            @PathVariable Long providerId
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(providerScholarshipService.listScholarshipsByProviderId(providerId))
        );
    }

    /** Returns full details of a provider's scholarship program for admin review. */
    @GetMapping("/{providerId}/scholarships/{scholarshipId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ScholarshipResponse>> getProviderScholarshipDetails(
            @PathVariable Long providerId,
            @PathVariable Long scholarshipId
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        providerScholarshipService.getScholarshipByProviderId(scholarshipId, providerId)
                )
        );
    }

    /** Lists recent audit log activity for a provider account. */
    @GetMapping("/{providerId}/activity")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<AuditLogSummaryResponse>>> listProviderActivity(
            @PathVariable Long providerId
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(auditLogService.listUserActivity(providerId))
        );
    }
}
