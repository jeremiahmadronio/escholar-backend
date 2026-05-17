package egov.scholarship.escholar.admin.dto;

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
