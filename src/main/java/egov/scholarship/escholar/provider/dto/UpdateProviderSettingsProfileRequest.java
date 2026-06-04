package egov.scholarship.escholar.provider.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request payload for updating a provider's own settings profile. */
public record UpdateProviderSettingsProfileRequest(
        @NotBlank(message = "Organization name is required.")
        @Size(max = 200, message = "Organization name must not exceed 200 characters.")
        String organizationName,

        @NotBlank(message = "Representative name is required.")
        @Size(max = 150, message = "Representative name must not exceed 150 characters.")
        String representativeName,

        @Size(max = 100, message = "Designation must not exceed 100 characters.")
        String designation,

        @Size(max = 30, message = "Contact number must not exceed 30 characters.")
        String contactPhone,

        @Size(max = 255, message = "Website must not exceed 255 characters.")
        String website
) {
}
