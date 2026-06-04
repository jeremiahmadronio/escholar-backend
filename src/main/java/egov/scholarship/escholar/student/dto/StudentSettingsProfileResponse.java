package egov.scholarship.escholar.student.dto;

import java.math.BigDecimal;

/** Student account and profile settings returned to the signed-in student. */
public record StudentSettingsProfileResponse(
        Long userId,
        String email,
        String firstName,
        String middleName,
        String lastName,
        String suffix,
        String contactNo,
        String school,
        String course,
        String yearLevel,
        BigDecimal gpa,
        String photoUrl
) {
}
