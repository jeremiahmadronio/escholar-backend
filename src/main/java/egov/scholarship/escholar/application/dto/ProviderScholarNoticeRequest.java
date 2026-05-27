package egov.scholarship.escholar.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProviderScholarNoticeRequest(
        @NotBlank(message = "Notice message is required.")
        @Size(max = 1500, message = "Notice message must not exceed 1500 characters.")
        String message
) {
}
