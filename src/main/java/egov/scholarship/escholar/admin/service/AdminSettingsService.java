package egov.scholarship.escholar.admin.service;

import egov.scholarship.escholar.admin.dto.AdminProfileResponse;
import egov.scholarship.escholar.admin.dto.ChangeAdminPasswordRequest;
import egov.scholarship.escholar.admin.dto.UpdateAdminProfileRequest;
import egov.scholarship.escholar.admin.model.AdminProfile;
import egov.scholarship.escholar.admin.repository.AdminProfileRepository;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserCredential;
import egov.scholarship.escholar.auth.repository.UserCredentialRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ConflictException;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import egov.scholarship.escholar.shared.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;

/**
 * Manages admin profile details, password changes, and email MFA preference.
 */
@Service
@RequiredArgsConstructor
public class AdminSettingsService {

    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final AdminProfileRepository adminProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final FileStorageService fileStorageService;

    /** Returns the current admin user's profile and account settings. */
    @Transactional(readOnly = true)
    public AdminProfileResponse getProfile(String email) {
        User user = findActiveUser(email);
        AdminProfile profile = adminProfileRepository.findById(user.getId()).orElse(null);
        return toResponse(user, profile);
    }

    /** Updates the admin user's username, name, suffix, and contact number. */
    @Transactional
    public AdminProfileResponse updateProfile(String email, UpdateAdminProfileRequest request) {
        User user = findActiveUser(email);
        String nextUsername = request.username().trim();
        String currentUsername = user.getUsername() != null ? user.getUsername().trim() : "";

        if (!nextUsername.equalsIgnoreCase(currentUsername)
                && userRepository.existsByUsernameIgnoreCaseAndDeleteStageNot(nextUsername, DeleteStage.HARD_DELETE)) {
            throw new ConflictException("Username is already taken.");
        }

        if (!nextUsername.equals(currentUsername)) {
            user.setUsername(nextUsername);
            userRepository.save(user);
        }

        AdminProfile profile = adminProfileRepository.findById(user.getId())
                .orElseGet(() -> {
                    AdminProfile created = new AdminProfile();
                    created.setUser(user);
                    return created;
                });

        profile.setFirstName(request.firstName().trim());
        profile.setLastName(request.lastName().trim());
        profile.setSuffix(trimToNull(request.suffix()));
        profile.setContactNo(trimToNull(request.contactNo()));

        AdminProfile savedProfile = adminProfileRepository.save(profile);
        return toResponse(user, savedProfile);
    }

    /** Enables or disables MFA for the admin account. */
    @Transactional
    public AdminProfileResponse updateMfaPreference(String email, boolean enabled) {
        User user = findActiveUser(email);
        user.setMfaEnabled(enabled);
        User savedUser = userRepository.save(user);
        AdminProfile profile = adminProfileRepository.findById(savedUser.getId()).orElse(null);
        return toResponse(savedUser, profile);
    }

    /** Verifies the current password and updates it to a new password. */
    @Transactional
    public void changePassword(String email, ChangeAdminPasswordRequest request) {
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new BadRequestException("New password and confirmation do not match.");
        }

        User user = findActiveUser(email);
        UserCredential credential = userCredentialRepository.findById(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Password credentials not found for this account."));

        if (!passwordEncoder.matches(request.currentPassword(), credential.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect.");
        }

        if (passwordEncoder.matches(request.newPassword(), credential.getPasswordHash())) {
            throw new BadRequestException("New password must be different from your current password.");
        }

        credential.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        credential.setPasswordChangedAt(LocalDateTime.now());
        credential.setMustChangePassword(false);
        userCredentialRepository.save(credential);
    }

    /** Stores a new profile photo for the admin and removes the old one. */
    @Transactional
    public AdminProfileResponse uploadPhoto(String email, MultipartFile file) {
        User user = findActiveUser(email);
        AdminProfile profile = adminProfileRepository.findById(user.getId())
                .orElseGet(() -> {
                    AdminProfile created = new AdminProfile();
                    created.setUser(user);
                    return created;
                });

        String previousPath = profile.getPhotoUrl();
        String newPath = fileStorageService.storeAdminPhoto(user.getId(), file);
        profile.setPhotoUrl(newPath);
        AdminProfile saved = adminProfileRepository.save(profile);

        if (previousPath != null && !previousPath.equals(newPath)) {
            fileStorageService.deleteIfExists(previousPath);
        }

        return toResponse(user, saved);
    }

    /** Loads the admin's stored profile photo as a downloadable resource. */
    @Transactional(readOnly = true)
    public PhotoDownload loadPhoto(Long userId) {
        AdminProfile profile = adminProfileRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin photo not found."));
        if (profile.getPhotoUrl() == null || profile.getPhotoUrl().isBlank()) {
            throw new ResourceNotFoundException("Admin photo not found.");
        }

        Resource resource = fileStorageService.loadAsResource(profile.getPhotoUrl());
        String path = profile.getPhotoUrl().toLowerCase();
        MediaType mediaType = MediaType.IMAGE_JPEG;
        if (path.endsWith(".png")) {
            mediaType = MediaType.IMAGE_PNG;
        } else if (path.endsWith(".webp")) {
            mediaType = MediaType.parseMediaType("image/webp");
        }
        return new PhotoDownload(resource, mediaType);
    }

    public record PhotoDownload(Resource resource, MediaType mediaType) {
    }

    private User findActiveUser(String email) {
        return userRepository.findByEmailIgnoreCaseAndDeleteStageNot(email, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Admin account not found."));
    }

    private static AdminProfileResponse toResponse(User user, AdminProfile profile) {
        String publicPhotoUrl = (profile != null && profile.getPhotoUrl() != null && !profile.getPhotoUrl().isBlank())
                ? "/api/admin/settings/photo/" + user.getId()
                : null;
        return new AdminProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getUsername(),
                profile != null ? profile.getFirstName() : null,
                profile != null ? profile.getLastName() : null,
                profile != null ? profile.getSuffix() : null,
                profile != null ? profile.getContactNo() : null,
                publicPhotoUrl,
                !Boolean.FALSE.equals(user.getMfaEnabled())
        );
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
