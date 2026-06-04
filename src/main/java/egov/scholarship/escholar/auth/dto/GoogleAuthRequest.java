package egov.scholarship.escholar.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** Request payload carrying a Google OAuth2 ID token. */
public record GoogleAuthRequest(
        @NotBlank(message = "Google ID token is required")
        String idToken
) {
}
