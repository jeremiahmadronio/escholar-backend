package egov.scholarship.escholar.auth.service;

import egov.scholarship.escholar.auth.dto.AuthResponse;
import egov.scholarship.escholar.auth.model.RefreshToken;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserCredential;
import egov.scholarship.escholar.auth.repository.RefreshTokenRepository;
import egov.scholarship.escholar.auth.repository.UserCredentialRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.ForbiddenException;
import egov.scholarship.escholar.shared.security.JwtService;
import egov.scholarship.escholar.student.repository.StudentProfileRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Shared authentication helper for account status validation, JWT/refresh token issuance,
 * and student profile completion checks.
 */
@Service
@RequiredArgsConstructor
public class AuthTokenAndValidationService {

    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final JwtService jwtService;

    /** Generates an access token and saves a new refresh token for the user session. */
    public AuthResponse issueTokens(User user, HttpServletRequest httpRequest, boolean profileCompleted) {
        String accessToken = jwtService.generateToken(user.getEmail(), user.getRole().name());
        String rawRefreshToken = UUID.randomUUID().toString() + "." + UUID.randomUUID();

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user);
        refreshToken.setTokenHash(sha256Hex(rawRefreshToken));
        refreshToken.setFamilyId(UUID.randomUUID());
        refreshToken.setExpiresAt(LocalDateTime.now().plusDays(7));
        refreshToken.setIpAddress(httpRequest.getRemoteAddr());
        refreshToken.setUserAgent(truncate(httpRequest.getHeader("User-Agent"), 255));
        refreshTokenRepository.save(refreshToken);

        return AuthResponse.authenticated(
                accessToken,
                rawRefreshToken,
                user.getId(),
                user.getEmail(),
                user.getRole(),
                profileCompleted
        );
    }

    /** Checks if the student profile has birthdate, contact number, school, course, and year level set. */
    public boolean isStudentProfileCompleted(Long userId) {
        return studentProfileRepository.findById(userId)
                .map(profile ->
                        profile.getBirthdate() != null
                                && isNotBlank(profile.getContactNo())
                                && isNotBlank(profile.getSchool())
                                && isNotBlank(profile.getCourse())
                                && isNotBlank(profile.getYearLevel())
                )
                .orElse(false);
    }

    /** Verifies that the account is active and not deleted, archived, or locked. */
    public void validateAccountActive(User user) {
        if (user.getDeleteStage() == DeleteStage.HARD_DELETE || user.getPurgedAt() != null) {
            throw new ForbiddenException("This account has been permanently deleted.");
        }
        if (user.getDeleteStage() == DeleteStage.SOFT_DELETE || user.getDeletedAt() != null) {
            throw new ForbiddenException("This account has been deleted. Please contact the administrator.");
        }
        if (user.getStatus() == Status.ARCHIVE) {
            throw new ForbiddenException("This account has been archived. Please contact the administrator.");
        }
        if (user.getStatus() == Status.LOCK) {
            UserCredential credential = userCredentialRepository.findById(user.getId()).orElse(null);
            LocalDateTime lockedUntil = credential != null ? credential.getLockedUntil() : null;
            if (lockedUntil != null && !lockedUntil.isAfter(LocalDateTime.now())) {
                user.setStatus(Status.ACTIVE);
                user.setStatusRemarks(null);
                userRepository.save(user);
                credential.setLockedUntil(null);
                credential.setFailedLoginAttempts(0);
                userCredentialRepository.save(credential);
                return;
            }
            if (lockedUntil != null) {
                throw new ForbiddenException("Your account is locked until " + lockedUntil + ". Please contact the administrator.");
            }
            throw new ForbiddenException("Your account is locked. Please contact the administrator.");
        }
        if (user.getStatus() != Status.ACTIVE) {
            throw new ForbiddenException("Your account is not active. Please contact the administrator.");
        }
    }

    /** Hashes a string with SHA-256 and returns lowercase hex characters. */
    public String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to hash token", ex);
        }
    }

    private boolean isNotBlank(String value) {
        return value != null && !value.isBlank();
    }

    private String truncate(String value, int maxLen) {
        if (value == null) return null;
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
