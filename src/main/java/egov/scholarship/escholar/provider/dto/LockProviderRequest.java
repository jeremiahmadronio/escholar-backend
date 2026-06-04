package egov.scholarship.escholar.provider.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/** Request payload for locking or unlocking an account with duration and remarks. */
public record LockProviderRequest(
        @Future(message = "lockUntil must be in the future")
        LocalDateTime lockUntil,

        @Size(max = 255, message = "Remarks must not exceed 255 characters")
        String remarks
) {
}
