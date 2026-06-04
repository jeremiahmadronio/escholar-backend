package egov.scholarship.escholar.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import egov.scholarship.escholar.shared.enums.Role;

/** Authentication response containing session tokens or MFA pending status. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuthResponse(
        boolean mfaRequired,
        String accessToken,
        String refreshToken,
        Long userId,
        String email,
        Role role,
        boolean profileCompleted
) {
    public static AuthResponse mfaPending(String email, Role role) {
        return new AuthResponse(true, null, null, null, email, role, true);
    }

    public static AuthResponse authenticated(
            String accessToken,
            String refreshToken,
            Long userId,
            String email,
            Role role,
            boolean profileCompleted
    ) {
        return new AuthResponse(false, accessToken, refreshToken, userId, email, role, profileCompleted);
    }
}
