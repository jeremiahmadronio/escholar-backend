package egov.scholarship.escholar.auth.service;

import egov.scholarship.escholar.auth.dto.AuthResponse;
import egov.scholarship.escholar.auth.dto.ForgotPasswordRequest;
import egov.scholarship.escholar.auth.dto.GoogleAuthRequest;
import egov.scholarship.escholar.auth.dto.LoginRequest;
import egov.scholarship.escholar.auth.dto.MfaVerifyRequest;
import egov.scholarship.escholar.auth.dto.RegisterStudentRequest;
import egov.scholarship.escholar.auth.dto.ResetPasswordRequest;
import egov.scholarship.escholar.auth.model.RefreshToken;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserCredential;
import egov.scholarship.escholar.auth.model.UserOauthAccount;
import egov.scholarship.escholar.auth.repository.RefreshTokenRepository;
import egov.scholarship.escholar.auth.repository.UserCredentialRepository;
import egov.scholarship.escholar.auth.repository.UserOauthAccountRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.auth.service.mfa.MfaProviderFactory;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.OauthProvider;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ConflictException;
import egov.scholarship.escholar.shared.exception.ForbiddenException;
import egov.scholarship.escholar.shared.exception.UnauthorizedException;
import egov.scholarship.escholar.shared.security.JwtService;
import egov.scholarship.escholar.student.model.StudentProfile;
import egov.scholarship.escholar.student.repository.StudentProfileRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final UserOauthAccountRepository userOauthAccountRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final MfaProviderFactory mfaProviderFactory;

    @Value("${app.oauth.google.client-id:}")
    private String googleClientId;

    @Value("${app.auth.mfa.enabled:false}")
    private boolean mfaFeatureEnabled;

    private final RestClient restClient = RestClient.create();

    @Transactional(readOnly = true)
    public boolean isEmailAvailable(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }
        String normalizedEmail = email.trim().toLowerCase();
        return !userRepository.existsByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE);
    }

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

        return issueTokens(savedUser, httpRequest, false);
    }

    @Transactional
    public AuthResponse login(LoginRequest request, HttpServletRequest httpRequest) {
        String normalizedEmail = request.email().trim().toLowerCase();

        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password."));

        validateAccountActive(user);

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

        boolean profileCompleted = isStudentProfileCompleted(user.getId());
        return issueTokens(user, httpRequest, profileCompleted);
    }

    @Transactional
    public AuthResponse verifyMfa(MfaVerifyRequest request, HttpServletRequest httpRequest) {
        String normalizedEmail = request.email().trim().toLowerCase();

        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new UnauthorizedException("Invalid account."));

        validateAccountActive(user);

        if (user.getRole() != Role.ADMIN && user.getRole() != Role.PROVIDER) {
            throw new BadRequestException("MFA verification is only applicable to Admin and Provider accounts.");
        }

        mfaProviderFactory.getDefaultProvider().verifyMfaCode(normalizedEmail, request.code());

        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        return issueTokens(user, httpRequest, true);
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public AuthResponse authenticateWithGoogle(GoogleAuthRequest request, HttpServletRequest httpRequest) {
        if (googleClientId == null || googleClientId.isBlank()) {
            throw new BadRequestException("Google OAuth is not configured on the server.");
        }

        Map<String, Object> tokenInfo;
        try {
            tokenInfo = restClient.get()
                    .uri("https://oauth2.googleapis.com/tokeninfo?id_token={token}", request.idToken())
                    .retrieve()
                    .body(Map.class);
        } catch (Exception ex) {
            throw new UnauthorizedException("Invalid or expired Google token.");
        }

        if (tokenInfo == null) {
            throw new UnauthorizedException("Invalid Google token response.");
        }

        String aud = String.valueOf(tokenInfo.getOrDefault("aud", ""));
        if (!googleClientId.equals(aud)) {
            throw new UnauthorizedException("Google token audience mismatch.");
        }

        String providerUserId = String.valueOf(tokenInfo.getOrDefault("sub", ""));
        String email = String.valueOf(tokenInfo.getOrDefault("email", "")).trim().toLowerCase();
        String givenName = String.valueOf(tokenInfo.getOrDefault("given_name", "Student")).trim();
        String familyName = String.valueOf(tokenInfo.getOrDefault("family_name", "User")).trim();
        String picture = tokenInfo.get("picture") != null ? String.valueOf(tokenInfo.get("picture")) : null;

        if (providerUserId.isBlank() || email.isBlank()) {
            throw new UnauthorizedException("Google account email could not be verified.");
        }

        User user = userOauthAccountRepository
                .findByProviderAndProviderUserId(OauthProvider.GOOGLE, providerUserId)
                .filter(oauth -> oauth.getUser().getDeleteStage() != DeleteStage.HARD_DELETE)
                .map(UserOauthAccount::getUser)
                .orElseGet(() -> createGoogleStudent(email, providerUserId, givenName, familyName, picture));

        validateAccountActive(user);

        if (user.getRole() != Role.STUDENT) {
            throw new ForbiddenException("Google Sign-In is only available for Student accounts.");
        }

        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        boolean profileCompleted = isStudentProfileCompleted(user.getId());
        return issueTokens(user, httpRequest, profileCompleted);
    }

    @Transactional
    public void resendMfaCode(ForgotPasswordRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new UnauthorizedException("Invalid account."));

        validateAccountActive(user);

        if (user.getRole() != Role.ADMIN && user.getRole() != Role.PROVIDER) {
            throw new BadRequestException("MFA is only applicable to Admin and Provider accounts.");
        }

        mfaProviderFactory.getDefaultProvider().sendMfaCode(normalizedEmail);
    }

    @Transactional
    public void requestPasswordReset(ForgotPasswordRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new BadRequestException("No active account found with that email address."));

        validateAccountActive(user);

        if (userCredentialRepository.findById(user.getId()).isEmpty()) {
            throw new BadRequestException("This account uses Google Sign-In and does not have a password.");
        }

        mfaProviderFactory.getDefaultProvider().sendPasswordResetCode(normalizedEmail);
    }

    public void verifyPasswordResetCode(MfaVerifyRequest request) {
        mfaProviderFactory.getDefaultProvider().checkPasswordResetCode(request.email(), request.code());
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        mfaProviderFactory.getDefaultProvider().consumePasswordResetCode(normalizedEmail, request.code());

        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new BadRequestException("Account not found."));

        validateAccountActive(user);

        UserCredential credential = userCredentialRepository.findById(user.getId())
                .orElseThrow(() -> new BadRequestException("Password credentials not found for this account."));

        if (passwordEncoder.matches(request.newPassword(), credential.getPasswordHash())) {
            throw new BadRequestException("New password must be different from your current password.");
        }

        credential.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        credential.setPasswordChangedAt(LocalDateTime.now());
        credential.setMustChangePassword(false);
        userCredentialRepository.save(credential);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = sha256Hex(rawRefreshToken);
        refreshTokenRepository.findByTokenHash(hash).ifPresent(token -> {
            token.setRevokedAt(LocalDateTime.now());
            refreshTokenRepository.save(token);
        });
    }

    @Transactional
    public AuthResponse getCurrentUser(String email) {
        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(email, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new UnauthorizedException("User not found."));

        validateAccountActive(user);

        boolean profileCompleted = user.getRole() != Role.STUDENT || isStudentProfileCompleted(user.getId());
        return AuthResponse.authenticated(null, null, user.getId(), user.getEmail(), user.getRole(), profileCompleted);
    }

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

    private User createGoogleStudent(
            String email,
            String providerUserId,
            String firstName,
            String lastName,
            String photoUrl
    ) {
        // Block if email is already used by any active or soft-deleted account (allowed only if HARD_DELETE)
        if (userRepository.existsByEmailIgnoreCaseAndDeleteStageNot(email, DeleteStage.HARD_DELETE)) {
            throw new ConflictException(
                    "This email is already registered with an existing account. Please sign in with your email and password."
            );
        }

        User newUser = new User();
        newUser.setEmail(email);
        newUser.setRole(Role.STUDENT);
        newUser.setStatus(Status.ACTIVE);
        newUser.setEmailVerified(true);
        newUser.setDeleteStage(DeleteStage.NONE);
        User saved = userRepository.save(newUser);

        StudentProfile profile = new StudentProfile();
        profile.setUser(saved);
        profile.setFirstName(firstName.isBlank() ? "Student" : firstName);
        profile.setLastName(lastName.isBlank() ? "User" : lastName);
        profile.setPhotoUrl(photoUrl);
        studentProfileRepository.save(profile);

        // Reuse existing OAuth row if previous linked user was HARD_DELETE, otherwise create new
        UserOauthAccount oauthAccount = userOauthAccountRepository
                .findByProviderAndProviderUserId(OauthProvider.GOOGLE, providerUserId)
                .map(existing -> {
                    existing.setUser(saved);
                    return existing;
                })
                .orElseGet(() -> UserOauthAccount.builder()
                        .user(saved)
                        .provider(OauthProvider.GOOGLE)
                        .providerUserId(providerUserId)
                        .build());
        userOauthAccountRepository.save(oauthAccount);

        return saved;
    }

    private AuthResponse issueTokens(User user, HttpServletRequest httpRequest, boolean profileCompleted) {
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

    private void validateAccountActive(User user) {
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

    private boolean isNotBlank(String value) {
        return value != null && !value.isBlank();
    }

    private String truncate(String value, int maxLen) {
        if (value == null) return null;
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to hash token", ex);
        }
    }
}
