package egov.scholarship.escholar.provider.dto;

import jakarta.validation.constraints.Size;

public record AccountStatusRemarksRequest(
        @Size(max = 255, message = "Remarks must not exceed 255 characters")
        String remarks
) {
}
