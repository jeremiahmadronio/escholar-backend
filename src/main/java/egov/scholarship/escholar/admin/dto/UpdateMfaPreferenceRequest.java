package egov.scholarship.escholar.admin.dto;

/** Request payload for toggling MFA on an account. */
public record UpdateMfaPreferenceRequest(boolean enabled) {
}
