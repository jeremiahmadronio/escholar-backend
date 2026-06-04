package egov.scholarship.escholar.student.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Request payload for updating a student's own settings profile. */
public record UpdateStudentSettingsProfileRequest(
        @NotBlank(message = "First name is required.")
        @Size(max = 100, message = "First name must not exceed 100 characters.")
        String firstName,

        @Size(max = 100, message = "Middle name must not exceed 100 characters.")
        String middleName,

        @NotBlank(message = "Last name is required.")
        @Size(max = 100, message = "Last name must not exceed 100 characters.")
        String lastName,

        @Size(max = 20, message = "Suffix must not exceed 20 characters.")
        String suffix,

        @Size(max = 40, message = "Contact number must not exceed 40 characters.")
        String contactNo,

        @Size(max = 200, message = "School must not exceed 200 characters.")
        String school,

        @Size(max = 150, message = "Course must not exceed 150 characters.")
        String course,

        @Size(max = 20, message = "Year level must not exceed 20 characters.")
        String yearLevel,

        @DecimalMin(value = "1.00", message = "GWA must be at least 1.00.")
        @DecimalMax(value = "5.00", message = "GWA must not exceed 5.00.")
        BigDecimal gpa
) {
}
