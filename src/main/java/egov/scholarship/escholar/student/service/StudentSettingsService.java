package egov.scholarship.escholar.student.service;

import egov.scholarship.escholar.admin.dto.ChangeAdminPasswordRequest;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserCredential;
import egov.scholarship.escholar.auth.repository.UserCredentialRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import egov.scholarship.escholar.shared.storage.FileStorageService;
import egov.scholarship.escholar.student.dto.StudentSettingsProfileResponse;
import egov.scholarship.escholar.student.dto.UpdateStudentSettingsProfileRequest;
import egov.scholarship.escholar.student.model.StudentProfile;
import egov.scholarship.escholar.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.Locale;

/** Manages student profile settings, photo uploads, and password updates. */
@Service
@RequiredArgsConstructor
public class StudentSettingsService {

    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final FileStorageService fileStorageService;

    /** Returns the student's current account and profile settings. */
    @Transactional(readOnly = true)
    public StudentSettingsProfileResponse getProfile(String email) {
        User user = findActiveUser(email);
        StudentProfile profile = findStudentProfile(user.getId());
        return toResponse(user, profile);
    }

    /** Updates editable student settings such as username, name, suffix, and contact info. */
    @Transactional
    public StudentSettingsProfileResponse updateProfile(
            String email,
            UpdateStudentSettingsProfileRequest request
    ) {
        User user = findActiveUser(email);
        StudentProfile profile = findStudentProfile(user.getId());

        profile.setFirstName(request.firstName().trim());
        profile.setMiddleName(trimToNull(request.middleName()));
        profile.setLastName(request.lastName().trim());
        profile.setSuffix(trimToNull(request.suffix()));
        profile.setContactNo(trimToNull(request.contactNo()));
        profile.setSchool(trimToNull(request.school()));
        profile.setCourse(trimToNull(request.course()));
        profile.setYearLevel(trimToNull(request.yearLevel()));
        profile.setGpa(request.gpa());

        StudentProfile saved = studentProfileRepository.save(profile);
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

    /** Stores a new profile photo for the student and deletes the previous local file. */
    @Transactional
    public StudentSettingsProfileResponse uploadPhoto(String email, MultipartFile file) {
        User user = findActiveUser(email);
        StudentProfile profile = findStudentProfile(user.getId());

        String previousPath = profile.getPhotoUrl();
        String newPath = fileStorageService.storeStudentPhoto(user.getId(), file);
        profile.setPhotoUrl(newPath);
        StudentProfile saved = studentProfileRepository.save(profile);

        if (previousPath != null && !previousPath.equals(newPath) && !isExternalUrl(previousPath)) {
            fileStorageService.deleteIfExists(previousPath);
        }

        return toResponse(user, saved);
    }

    /** Loads the student's stored profile photo as a downloadable resource. */
    @Transactional(readOnly = true)
    public PhotoDownload loadPhoto(Long userId) {
        StudentProfile profile = findStudentProfile(userId);
        if (profile.getPhotoUrl() == null || profile.getPhotoUrl().isBlank() || isExternalUrl(profile.getPhotoUrl())) {
            throw new ResourceNotFoundException("Student profile photo not found.");
        }
        Resource resource = fileStorageService.loadAsResource(profile.getPhotoUrl());
        MediaType mediaType = detectMediaType(profile.getPhotoUrl());
        return new PhotoDownload(resource, mediaType);
    }

    private User findActiveUser(String email) {
        return userRepository.findByEmailIgnoreCaseAndDeleteStageNot(email, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
    }

    private StudentProfile findStudentProfile(Long userId) {
        return studentProfileRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
    }

    private StudentSettingsProfileResponse toResponse(User user, StudentProfile profile) {
        String rawPhoto = profile.getPhotoUrl();
        String photoEndpoint = null;
        if (rawPhoto != null && !rawPhoto.isBlank()) {
            photoEndpoint = isExternalUrl(rawPhoto)
                    ? rawPhoto
                    : "/api/student/settings/photo/" + user.getId();
        }
        return new StudentSettingsProfileResponse(
                user.getId(),
                user.getEmail(),
                profile.getFirstName(),
                profile.getMiddleName(),
                profile.getLastName(),
                profile.getSuffix(),
                profile.getContactNo(),
                profile.getSchool(),
                profile.getCourse(),
                profile.getYearLevel(),
                profile.getGpa(),
                photoEndpoint
        );
    }

    private boolean isExternalUrl(String path) {
        String lower = path.trim().toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    private String trimToNull(String val) {
        if (val == null) return null;
        String trimmed = val.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private MediaType detectMediaType(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (lower.endsWith(".webp")) return MediaType.parseMediaType("image/webp");
        return MediaType.IMAGE_JPEG;
    }

    public record PhotoDownload(Resource resource, MediaType mediaType) {
    }
}
