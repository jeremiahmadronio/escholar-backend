package egov.scholarship.escholar.student.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Detailed student profile DTO for the admin student details view.
 */
public record StudentDetailResponse(
        Long userId,
        String email,
        String firstName,
        String middleName,
        String lastName,
        String fullName,
        LocalDate birthdate,
        String contactNo,
        String street,
        String barangay,
        String city,
        String province,
        String zipCode,
        String school,
        String course,
        String yearLevel,
        BigDecimal gpa,
        String photoUrl,
        String loginMethod,
        String accountStatus,
        LocalDateTime createdAt,
        LocalDateTime lastLoginAt
) {
}
