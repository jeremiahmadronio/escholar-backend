package egov.scholarship.escholar.provider.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record LockProviderRequest(
        @Future(message = "lockUntil must be in the future")
        LocalDateTime lockUntil,

        @Size(max = 255, message = "Remarks must not exceed 255 characters")
        String remarks
) {
}
