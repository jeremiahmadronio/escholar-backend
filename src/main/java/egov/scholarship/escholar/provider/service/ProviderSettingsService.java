package egov.scholarship.escholar.provider.service;

import egov.scholarship.escholar.admin.dto.ChangeAdminPasswordRequest;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserCredential;
import egov.scholarship.escholar.auth.repository.UserCredentialRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.provider.dto.ProviderSettingsProfileResponse;
import egov.scholarship.escholar.provider.dto.UpdateProviderSettingsProfileRequest;
import egov.scholarship.escholar.provider.model.ProviderProfile;
import egov.scholarship.escholar.provider.repository.ProviderProfileRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.exception.BadRequestException;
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

/** Manages provider organization settings, logo uploads, and password updates. */
@Service
@RequiredArgsConstructor
public class ProviderSettingsService {

    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final FileStorageService fileStorageService;

    /** Returns the current provider user's account and organization settings. */
    @Transactional(readOnly = true)
    public ProviderSettingsProfileResponse getProfile(String email) {
        User user = findActiveUser(email);
        ProviderProfile profile = findProviderProfile(user.getId());
        return toResponse(user, profile);
    }

    /** Updates the provider's username, representative details, and organization contact info. */
    @Transactional
    public ProviderSettingsProfileResponse updateProfile(
            String email,
            UpdateProviderSettingsProfileRequest request
    ) {
        User user = findActiveUser(email);
        ProviderProfile profile = findProviderProfile(user.getId());

        profile.setOrganizationName(request.organizationName().trim());
        profile.setRepresentativeName(request.representativeName().trim());
        profile.setDesignation(trimToNull(request.designation()));
        profile.setContactPhone(trimToNull(request.contactPhone()));
        profile.setWebsite(trimToNull(request.website()));

        ProviderProfile saved = providerProfileRepository.save(profile);
        return toResponse(user, saved);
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

    /** Uploads a new organization logo for the provider and deletes the previous one. */
    @Transactional
    public ProviderSettingsProfileResponse uploadLogo(String email, MultipartFile file) {
        User user = findActiveUser(email);
        ProviderProfile profile = findProviderProfile(user.getId());

        String previousPath = profile.getLogoUrl();
        String newPath = fileStorageService.storeProviderPhoto(user.getId(), file);
        profile.setLogoUrl(newPath);
        ProviderProfile saved = providerProfileRepository.save(profile);

        if (previousPath != null && !previousPath.equals(newPath)) {
            fileStorageService.deleteIfExists(previousPath);
        }

        return toResponse(user, saved);
    }

    /** Loads the provider's stored logo as a downloadable resource. */
    @Transactional(readOnly = true)
    public LogoDownload loadLogo(Long userId) {
        ProviderProfile profile = findProviderProfile(userId);
        if (profile.getLogoUrl() == null || profile.getLogoUrl().isBlank()) {
            throw new ResourceNotFoundException("Provider logo not found.");
        }
        Resource resource = fileStorageService.loadAsResource(profile.getLogoUrl());
        MediaType mediaType = detectMediaType(profile.getLogoUrl());
        return new LogoDownload(resource, mediaType);
    }

    private User findActiveUser(String email) {
        return userRepository.findByEmailIgnoreCaseAndDeleteStageNot(email, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
    }

    private ProviderProfile findProviderProfile(Long userId) {
        return providerProfileRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Provider profile not found."));
    }

    private ProviderSettingsProfileResponse toResponse(User user, ProviderProfile profile) {
        String logoEndpoint = profile.getLogoUrl() != null && !profile.getLogoUrl().isBlank()
                ? "/api/provider/settings/logo/" + user.getId()
                : null;
        return new ProviderSettingsProfileResponse(
                user.getId(),
                user.getEmail(),
                profile.getOrganizationName(),
                profile.getOrganizationType() != null ? profile.getOrganizationType().name() : "",
                profile.getRepresentativeName(),
                profile.getDesignation(),
                profile.getContactPhone(),
                profile.getWebsite(),
                logoEndpoint
        );
    }

    private MediaType detectMediaType(String path) {
        String lower = path.toLowerCase();
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (lower.endsWith(".webp")) return MediaType.parseMediaType("image/webp");
        return MediaType.IMAGE_JPEG;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public record LogoDownload(Resource resource, MediaType mediaType) {
    }
}
