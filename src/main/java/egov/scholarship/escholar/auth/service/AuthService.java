package egov.scholarship.escholar.auth.service;

import egov.scholarship.escholar.auth.dto.AuthResponse;
import egov.scholarship.escholar.auth.dto.ForgotPasswordRequest;
import egov.scholarship.escholar.auth.dto.GoogleAuthRequest;
import egov.scholarship.escholar.auth.dto.LoginRequest;
import egov.scholarship.escholar.auth.dto.MfaVerifyRequest;
import egov.scholarship.escholar.auth.dto.RegisterStudentRequest;
import egov.scholarship.escholar.auth.dto.ResetPasswordRequest;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserCredential;
import egov.scholarship.escholar.auth.repository.RefreshTokenRepository;
import egov.scholarship.escholar.auth.repository.UserCredentialRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.auth.service.mfa.MfaProviderFactory;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ConflictException;
import egov.scholarship.escholar.shared.exception.UnauthorizedException;
import egov.scholarship.escholar.student.model.StudentProfile;
import egov.scholarship.escholar.student.repository.StudentProfileRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** Handles login, student registration, MFA verification, and session logout. */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final MfaProviderFactory mfaProviderFactory;
    private final AuthTokenAndValidationService tokenAndValidationService;
    private final GoogleOAuthService googleOAuthService;
    private final PasswordResetService passwordResetService;

    @Value("${app.auth.mfa.enabled:false}")
    private boolean mfaFeatureEnabled;

    /** Checks if an email is available for a new registration. */
    @Transactional(readOnly = true)
    public boolean isEmailAvailable(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }
        String normalizedEmail = email.trim().toLowerCase();
        return !userRepository.existsByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE);
    }

    /** Registers a new student account, saves initial profile info, and issues session tokens. */
    @Transactional
    public AuthResponse registerStudent(RegisterStudentRequest request, HttpServletRequest httpRequest) {
        String normalizedEmail = request.email().trim().toLowerCase();

        if (userRepository.existsByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE)) {
            throw new ConflictException("This email is already in use.");
        }

        User user = new User();
        user.setEmail(normalizedEmail);
        user.setRole(Role.STUDENT);
        user.setStatus(Status.ACTIVE);
        user.setEmailVerified(false);
        user.setDeleteStage(DeleteStage.NONE);
        user.setLastLoginAt(LocalDateTime.now());
        User savedUser = userRepository.save(user);

        UserCredential credential = UserCredential.builder()
                .user(savedUser)
                .passwordHash(passwordEncoder.encode(request.password()))
                .mustChangePassword(false)
                .failedLoginAttempts(0)
                .build();
        userCredentialRepository.save(credential);

        StudentProfile profile = new StudentProfile();
        profile.setUser(savedUser);
        profile.setFirstName(request.firstName().trim());
        profile.setLastName(request.lastName().trim());
        if (request.middleName() != null && !request.middleName().isBlank()) {
            profile.setMiddleName(request.middleName().trim());
        }
        studentProfileRepository.save(profile);

        return tokenAndValidationService.issueTokens(savedUser, httpRequest, false);
    }

    /** Authenticates a user with email and password, triggering MFA when required. */
    @Transactional
    public AuthResponse login(LoginRequest request, HttpServletRequest httpRequest) {
        String normalizedEmail = request.email().trim().toLowerCase();

        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password."));

        tokenAndValidationService.validateAccountActive(user);

        UserCredential credential = userCredentialRepository.findById(user.getId())
                .orElseThrow(() -> new UnauthorizedException("This account uses Google Sign-In. Please continue with Google."));

        if (!passwordEncoder.matches(request.password(), credential.getPasswordHash())) {
            throw new UnauthorizedException("Invalid email or password.");
        }

        // MFA is required for ADMIN and PROVIDER when enabled globally and not disabled per user
        boolean mfaRequired = mfaFeatureEnabled
                && (user.getRole() == Role.ADMIN || user.getRole() == Role.PROVIDER)
                && !Boolean.FALSE.equals(user.getMfaEnabled());
        if (mfaRequired) {
            mfaProviderFactory.getDefaultProvider().sendMfaCode(user.getEmail());
            return AuthResponse.mfaPending(user.getEmail(), user.getRole());
        }

        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        boolean profileCompleted = tokenAndValidationService.isStudentProfileCompleted(user.getId());
        return tokenAndValidationService.issueTokens(user, httpRequest, profileCompleted);
    }

    /** Verifies an MFA code for an admin or provider and completes login. */
    @Transactional
    public AuthResponse verifyMfa(MfaVerifyRequest request, HttpServletRequest httpRequest) {
        String normalizedEmail = request.email().trim().toLowerCase();

        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new UnauthorizedException("Invalid account."));

        tokenAndValidationService.validateAccountActive(user);

        if (user.getRole() != Role.ADMIN && user.getRole() != Role.PROVIDER) {
            throw new BadRequestException("MFA verification is only applicable to Admin and Provider accounts.");
        }

        mfaProviderFactory.getDefaultProvider().verifyMfaCode(normalizedEmail, request.code());

        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        return tokenAndValidationService.issueTokens(user, httpRequest, true);
    }

    /** Authenticates or registers a student using a Google ID token. */
    @Transactional
    public AuthResponse authenticateWithGoogle(GoogleAuthRequest request, HttpServletRequest httpRequest) {
        return googleOAuthService.authenticateWithGoogle(request, httpRequest);
    }

    /** Re-sends a fresh MFA verification code to an admin or provider account. */
    @Transactional
    public void resendMfaCode(ForgotPasswordRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new UnauthorizedException("Invalid account."));

        tokenAndValidationService.validateAccountActive(user);

        if (user.getRole() != Role.ADMIN && user.getRole() != Role.PROVIDER) {
            throw new BadRequestException("MFA is only applicable to Admin and Provider accounts.");
        }

        mfaProviderFactory.getDefaultProvider().sendMfaCode(normalizedEmail);
    }

    /** Sends a password reset verification code to the user's email. */
    @Transactional
    public void requestPasswordReset(ForgotPasswordRequest request) {
        passwordResetService.requestPasswordReset(request);
    }

    /** Validates a password reset code without consuming it. */
    public void verifyPasswordResetCode(MfaVerifyRequest request) {
        passwordResetService.verifyPasswordResetCode(request);
    }

    /** Consumes the reset code and updates the user's password. */
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        passwordResetService.resetPassword(request);
    }

    /** Revokes the provided refresh token to end the session. */
    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = tokenAndValidationService.sha256Hex(rawRefreshToken);
        refreshTokenRepository.findByTokenHash(hash).ifPresent(token -> {
            token.setRevokedAt(LocalDateTime.now());
            refreshTokenRepository.save(token);
        });
    }

    /** Returns the authenticated user's basic account info and profile completion flag. */
    @Transactional
    public AuthResponse getCurrentUser(String email) {
        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(email, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new UnauthorizedException("User not found."));

        tokenAndValidationService.validateAccountActive(user);

        boolean profileCompleted = user.getRole() != Role.STUDENT
                || tokenAndValidationService.isStudentProfileCompleted(user.getId());
        return AuthResponse.authenticated(null, null, user.getId(), user.getEmail(), user.getRole(), profileCompleted);
    }

    /** Returns whether the student has filled in all required profile fields. */
    public boolean isStudentProfileCompleted(Long userId) {
        return tokenAndValidationService.isStudentProfileCompleted(userId);
    }
}
