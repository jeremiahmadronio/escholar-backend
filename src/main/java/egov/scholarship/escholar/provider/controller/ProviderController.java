package egov.scholarship.escholar.provider.controller;

import egov.scholarship.escholar.provider.dto.CreateProviderRequest;
import egov.scholarship.escholar.provider.dto.ProviderResponse;
import egov.scholarship.escholar.provider.dto.ProviderResponse.ProviderDocumentResponse;
import egov.scholarship.escholar.provider.dto.UpdateProviderRequest;
import egov.scholarship.escholar.provider.service.ProviderService;
import egov.scholarship.escholar.provider.service.ProviderService.DocumentDownload;
import egov.scholarship.escholar.provider.service.ProviderService.LogoDownload;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import egov.scholarship.escholar.shared.enums.DocType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/providers")
@RequiredArgsConstructor
public class ProviderController {

    private final ProviderService providerService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ProviderResponse>> createProvider(
            @Valid @RequestBody CreateProviderRequest request,
            Authentication authentication
    ) {
        ProviderResponse response = providerService.createProvider(request, authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Provider account created successfully.", response));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Page<ProviderResponse>>> listProviders(
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(ApiResponse.ok(providerService.listProviders(pageable)));
    }

    @GetMapping("/{providerId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROVIDER')")
    public ResponseEntity<ApiResponse<ProviderResponse>> getProvider(
            @PathVariable Long providerId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(ApiResponse.ok(providerService.getProvider(providerId, authentication)));
    }

    @PutMapping("/{providerId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROVIDER')")
    public ResponseEntity<ApiResponse<ProviderResponse>> updateProvider(
            @PathVariable Long providerId,
            @Valid @RequestBody UpdateProviderRequest request,
            Authentication authentication
    ) {
        ProviderResponse response = providerService.updateProvider(providerId, request, authentication);
        return ResponseEntity.ok(ApiResponse.ok("Provider account updated successfully.", response));
    }

    @PostMapping(value = "/{providerId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'PROVIDER')")
    public ResponseEntity<ApiResponse<ProviderDocumentResponse>> uploadDocument(
            @PathVariable Long providerId,
            @RequestParam("docType") DocType docType,
            @RequestParam(value = "expiresAt", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiresAt,
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) {
        ProviderDocumentResponse response = providerService.uploadDocument(
                providerId, docType, expiresAt, file, authentication
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Document uploaded successfully.", response));
    }

    @GetMapping("/{providerId}/documents/{docId}/download")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROVIDER')")
    public ResponseEntity<Resource> downloadDocument(
            @PathVariable Long providerId,
            @PathVariable Long docId,
            Authentication authentication
    ) {
        DocumentDownload download = providerService.loadDocument(providerId, docId, authentication);
        MediaType mediaType = (download.mimeType() != null && !download.mimeType().isBlank())
                ? MediaType.parseMediaType(download.mimeType())
                : MediaType.APPLICATION_OCTET_STREAM;

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + download.originalFilename() + "\"")
                .body(download.resource());
    }

    @DeleteMapping("/{providerId}/documents/{docId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROVIDER')")
    public ResponseEntity<ApiResponse<Void>> deleteDocument(
            @PathVariable Long providerId,
            @PathVariable Long docId,
            Authentication authentication
    ) {
        providerService.deleteDocument(providerId, docId, authentication);
        return ResponseEntity.ok(ApiResponse.okMessage("Document deleted successfully."));
    }

    @PostMapping(value = "/{providerId}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'PROVIDER')")
    public ResponseEntity<ApiResponse<ProviderResponse>> uploadLogo(
            @PathVariable Long providerId,
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) {
        ProviderResponse response = providerService.uploadLogo(providerId, file, authentication);
        return ResponseEntity.ok(ApiResponse.ok("Provider logo updated successfully.", response));
    }

    @GetMapping("/{providerId}/logo")
    public ResponseEntity<Resource> getLogo(@PathVariable Long providerId) {
        LogoDownload logo = providerService.loadLogo(providerId);
        return ResponseEntity.ok()
                .contentType(logo.mediaType())
                .body(logo.resource());
    }
}
