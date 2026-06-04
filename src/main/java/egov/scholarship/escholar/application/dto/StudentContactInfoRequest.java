package egov.scholarship.escholar.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request payload for a scholar's grant claiming contact information. */
public record StudentContactInfoRequest(
        @NotBlank(message = "Active contact number is required.")
        @Size(max = 50, message = "Contact number must not exceed 50 characters.")
        String contactNumber,
        @Size(max = 120, message = "Preferred contact channel must not exceed 120 characters.")
        String preferredChannel,
        @Size(max = 500, message = "Notes must not exceed 500 characters.")
        String notes
) {
}
