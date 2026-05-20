package egov.scholarship.escholar.scholarship.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateScholarshipStatusRequest(
        @NotBlank(message = "Status is required.")
        String status
) {
}
