package egov.scholarship.escholar.provider.dto;

/** Provider account and organization settings returned to the signed-in provider. */
public record ProviderSettingsProfileResponse(
        Long userId,
        String email,
        String organizationName,
        String organizationType,
        String representativeName,
        String designation,
        String contactPhone,
        String website,
        String logoUrl
) {
}
