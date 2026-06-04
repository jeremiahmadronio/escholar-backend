package egov.scholarship.escholar.admin.controller;

import egov.scholarship.escholar.admin.dto.AdminProfileResponse;
import egov.scholarship.escholar.admin.dto.ChangeAdminPasswordRequest;
import egov.scholarship.escholar.admin.dto.UpdateAdminProfileRequest;
import egov.scholarship.escholar.admin.dto.UpdateMfaPreferenceRequest;
import egov.scholarship.escholar.admin.service.AdminSettingsService;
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

/** Exposes profile, MFA, password, and photo endpoints for admin settings. */
@NullMarked
@RestController
@RequestMapping("/api/admin/settings")
@RequiredArgsConstructor
public class AdminSettingsController {

    private final AdminSettingsService adminSettingsService;

    /** Returns the signed-in admin's profile and MFA settings. */
    @GetMapping("/profile")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AdminProfileResponse>> getProfile(Authentication authentication) {
        return ResponseEntity.ok(
                ApiResponse.ok(adminSettingsService.getProfile(authentication.getName()))
        );
    }

    /** Updates the signed-in admin's profile details. */
    @PutMapping("/profile")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AdminProfileResponse>> updateProfile(
            Authentication authentication,
            @Valid @RequestBody UpdateAdminProfileRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "Administrator profile updated.",
                        adminSettingsService.updateProfile(authentication.getName(), request)
                )
        );
    }

    /** Enables or disables MFA for the signed-in admin. */
    @PatchMapping("/mfa")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AdminProfileResponse>> updateMfaPreference(
            Authentication authentication,
            @RequestBody UpdateMfaPreferenceRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        request.enabled()
                                ? "Email two-factor authentication enabled."
                                : "Email two-factor authentication disabled.",
                        adminSettingsService.updateMfaPreference(authentication.getName(), request.enabled())
                )
        );
    }

    /** Changes the signed-in admin's password. */
    @PatchMapping("/password")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            Authentication authentication,
            @Valid @RequestBody ChangeAdminPasswordRequest request
    ) {
        adminSettingsService.changePassword(authentication.getName(), request);
        return ResponseEntity.ok(ApiResponse.ok("Password updated successfully.", null));
    }

    /** Uploads a new profile photo for the signed-in admin. */
    @PostMapping(value = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AdminProfileResponse>> uploadPhoto(
            Authentication authentication,
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "Profile photo updated.",
                        adminSettingsService.uploadPhoto(authentication.getName(), file)
                )
        );
    }

    /** Serves an admin's stored profile photo. */
    @GetMapping("/photo/{userId}")
    public ResponseEntity<Resource> getPhoto(@PathVariable Long userId) {
        AdminSettingsService.PhotoDownload download = adminSettingsService.loadPhoto(userId);
        return ResponseEntity.ok()
                .contentType(download.mediaType())
                .body(download.resource());
    }
}
