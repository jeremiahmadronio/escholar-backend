package egov.scholarship.escholar.provider.dto;

import egov.scholarship.escholar.shared.enums.OrganizationType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateProviderRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email format")
        @Size(max = 255, message = "Email must not exceed 255 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 128, message = "Password must be at least 8 characters")
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,}$",
                message = "Password must include uppercase, lowercase, number, and special character"
        )
        String password,

        @NotBlank(message = "Organization name is required")
        @Size(max = 200, message = "Organization name must not exceed 200 characters")
        String organizationName,

        @NotNull(message = "Organization type is required")
        OrganizationType organizationType,

        @Size(max = 200, message = "Parent agency must not exceed 200 characters")
        String parentAgency,

        @Size(max = 100, message = "Registration number must not exceed 100 characters")
        String registrationNo,

        @Size(max = 30, message = "TIN must not exceed 30 characters")
        @Pattern(
                regexp = "^$|^[0-9\\-]{9,20}$",
                message = "Invalid TIN format"
        )
        String tin,

        @Size(max = 255, message = "Street must not exceed 255 characters")
        String street,

        @Size(max = 100, message = "Barangay must not exceed 100 characters")
        String barangay,

        @Size(max = 100, message = "City must not exceed 100 characters")
        String city,

        @Size(max = 100, message = "Province must not exceed 100 characters")
        String province,

        @Size(max = 10, message = "Zip code must not exceed 10 characters")
        @Pattern(
                regexp = "^$|^\\d{4,10}$",
                message = "Zip code must be 4 to 10 digits"
        )
        String zipCode,

        @Size(max = 20, message = "PSGC code must not exceed 20 characters")
        String psgcCode,

        @Size(max = 255, message = "Website must not exceed 255 characters")
        @Pattern(
                regexp = "^$|^https?://.*",
                message = "Website must start with http:// or https://"
        )
        String website,

        @Size(max = 5000, message = "Description must not exceed 5000 characters")
        String description,

        @NotBlank(message = "Representative name is required")
        @Size(max = 150, message = "Representative name must not exceed 150 characters")
        String representativeName,

        @Size(max = 100, message = "Designation must not exceed 100 characters")
        String designation,

        @Size(max = 30, message = "Contact phone must not exceed 30 characters")
        @Pattern(
                regexp = "^$|^[0-9+\\-()\\s]{7,20}$",
                message = "Invalid contact phone format"
        )
        String contactPhone
) {
}
