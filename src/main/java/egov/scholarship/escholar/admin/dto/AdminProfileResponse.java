package egov.scholarship.escholar.admin.dto;

/** Profile and MFA settings payload returned for an admin user. */
public record AdminProfileResponse(
        Long userId,
        String email,
        String username,
        String firstName,
        String lastName,
        String suffix,
        String contactNo,
        String photoUrl,
        boolean mfaEnabled
) {
}
