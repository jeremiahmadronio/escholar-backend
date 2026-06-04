package egov.scholarship.escholar.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request payload for approving or rejecting an application with optional remarks. */
public record ProviderApplicationDecisionRequest(
        @NotBlank(message = "Decision status is required.")
        String status,
        @Size(max = 1000, message = "Review remarks must not exceed 1000 characters.")
        String reviewRemarks
) {
}
