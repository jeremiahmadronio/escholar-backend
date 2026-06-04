package egov.scholarship.escholar.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request payload for sending a grant coordination notice to an approved scholar. */
public record ProviderScholarNoticeRequest(
        @NotBlank(message = "Notice message is required.")
        @Size(max = 1500, message = "Notice message must not exceed 1500 characters.")
        String message
) {
}
