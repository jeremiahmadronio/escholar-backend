package egov.scholarship.escholar.scholarship.dto;

import jakarta.validation.constraints.NotBlank;

/** Request payload for changing a scholarship's publication status. */
public record UpdateScholarshipStatusRequest(
        @NotBlank(message = "Status is required.")
        String status
) {
}
