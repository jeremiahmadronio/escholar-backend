package egov.scholarship.escholar.auth.service;

import egov.scholarship.escholar.auth.dto.AuthResponse;
import egov.scholarship.escholar.auth.dto.GoogleAuthRequest;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserOauthAccount;
import egov.scholarship.escholar.auth.repository.UserOauthAccountRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.OauthProvider;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ConflictException;
import egov.scholarship.escholar.shared.exception.ForbiddenException;
import egov.scholarship.escholar.shared.exception.UnauthorizedException;
import egov.scholarship.escholar.student.model.StudentProfile;
import egov.scholarship.escholar.student.repository.StudentProfileRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Handles Google OAuth2 ID-token verification and student account provisioning/sign-in.
 */
@Service
@RequiredArgsConstructor
public class GoogleOAuthService {

    private final UserRepository userRepository;
    private final UserOauthAccountRepository userOauthAccountRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final AuthTokenAndValidationService tokenAndValidationService;

    @Value("${app.oauth.google.client-id:}")
    private String googleClientId;

    private final RestClient restClient = RestClient.create();

    /** Verifies a Google ID token and signs in or creates a student account. */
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

        tokenAndValidationService.validateAccountActive(user);

        if (user.getRole() != Role.STUDENT) {
            throw new ForbiddenException("Google Sign-In is only available for Student accounts.");
        }

        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        boolean profileCompleted = tokenAndValidationService.isStudentProfileCompleted(user.getId());
        return tokenAndValidationService.issueTokens(user, httpRequest, profileCompleted);
    }

    private User createGoogleStudent(
            String email,
            String providerUserId,
            String firstName,
            String lastName,
            String photoUrl
    ) {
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
}
