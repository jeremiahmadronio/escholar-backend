package egov.scholarship.escholar.provider.controller;

import egov.scholarship.escholar.admin.dto.ChangeAdminPasswordRequest;
import egov.scholarship.escholar.provider.dto.ProviderSettingsProfileResponse;
import egov.scholarship.escholar.provider.dto.UpdateProviderSettingsProfileRequest;
import egov.scholarship.escholar.provider.service.ProviderSettingsService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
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

/** Exposes profile, password, and logo endpoints for provider settings. */
@NullMarked
@RestController
@RequestMapping("/api/provider/settings")
@RequiredArgsConstructor
public class ProviderSettingsController {

    private final ProviderSettingsService providerSettingsService;

    /** Returns the signed-in provider's settings profile. */
    @GetMapping("/profile")
    @PreAuthorize("hasRole('PROVIDER')")
    public ResponseEntity<ApiResponse<ProviderSettingsProfileResponse>> getProfile(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(providerSettingsService.getProfile(authentication.getName()))
        );
    }

    /** Updates the signed-in provider's settings profile. */
    @PutMapping("/profile")
    @PreAuthorize("hasRole('PROVIDER')")
    public ResponseEntity<ApiResponse<ProviderSettingsProfileResponse>> updateProfile(
            Authentication authentication,
            @Valid @RequestBody UpdateProviderSettingsProfileRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "Provider profile updated.",
                        providerSettingsService.updateProfile(authentication.getName(), request)
                )
        );
    }

    /** Changes the signed-in provider's password. */
    @PatchMapping("/password")
    @PreAuthorize("hasRole('PROVIDER')")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            Authentication authentication,
            @Valid @RequestBody ChangeAdminPasswordRequest request
    ) {
        providerSettingsService.changePassword(authentication.getName(), request);
        return ResponseEntity.ok(ApiResponse.ok("Password updated successfully.", null));
    }

    /** Uploads a new organization logo for the signed-in provider. */
    @PostMapping(value = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('PROVIDER')")
    public ResponseEntity<ApiResponse<ProviderSettingsProfileResponse>> uploadLogo(
            Authentication authentication,
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "Organization logo updated.",
                        providerSettingsService.uploadLogo(authentication.getName(), file)
                )
        );
    }

    /** Serves a provider's stored organization logo. */
    @GetMapping("/logo/{userId}")
    public ResponseEntity<Resource> getLogo(@PathVariable Long userId) {
        ProviderSettingsService.LogoDownload download = providerSettingsService.loadLogo(userId);
        return ResponseEntity.ok()
                .contentType(download.mediaType())
                .body(download.resource());
    }
}
