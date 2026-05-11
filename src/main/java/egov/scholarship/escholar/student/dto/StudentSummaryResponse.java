package egov.scholarship.escholar.student.dto;

import egov.scholarship.escholar.shared.enums.Status;

import java.time.LocalDateTime;

/**
 * Lightweight row DTO for the admin student accounts table.
 */
public record StudentSummaryResponse(
        Long userId,
        String firstName,
        String middleName,
        String lastName,
        String fullName,
        String email,
        String photoUrl,
        String loginMethod,
        LocalDateTime createdAt,
        LocalDateTime lastLoginAt,
        String accountStatus
) {
    public StudentSummaryResponse(
            Long userId,
            String firstName,
            String middleName,
            String lastName,
            String email,
            String photoUrl,
            Long oauthAccountCount,
            LocalDateTime createdAt,
            LocalDateTime lastLoginAt,
            Status status
    ) {
        this(
                userId,
                firstName,
                middleName,
                lastName,
                buildFullName(firstName, middleName, lastName),
                email,
                photoUrl,
                (oauthAccountCount != null && oauthAccountCount > 0L) ? "GOOGLE" : "MANUAL",
                createdAt,
                lastLoginAt,
                status != null ? status.name() : null
        );
    }

    private static String buildFullName(String firstName, String middleName, String lastName) {
        StringBuilder sb = new StringBuilder();
        if (firstName != null && !firstName.isBlank()) {
            sb.append(firstName.trim());
        }
        if (middleName != null && !middleName.isBlank()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(middleName.trim());
        }
        if (lastName != null && !lastName.isBlank()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(lastName.trim());
        }
        return sb.toString();
    }
}
