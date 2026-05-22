package egov.scholarship.escholar.provider.dto;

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
