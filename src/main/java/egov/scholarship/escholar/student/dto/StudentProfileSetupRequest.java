package egov.scholarship.escholar.student.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record StudentProfileSetupRequest(
        @NotNull(message = "Birthday is required")
        LocalDate birthdate,

        @NotBlank(message = "Mobile number is required")
        @Size(max = 30)
        String contactNo,

        @NotBlank(message = "Current school is required")
        @Size(max = 200)
        String school,

        @NotBlank(message = "Course / program is required")
        @Size(max = 150)
        String course,

        @NotBlank(message = "Year level is required")
        @Size(max = 20)
        String yearLevel,

        @NotBlank(message = "City / municipality is required")
        @Size(max = 100)
        String city,

        @NotBlank(message = "Province is required")
        @Size(max = 100)
        String province,

        // Optional fields
        @DecimalMin(value = "1.00", message = "GWA must be between 1.00 and 5.00")
        @DecimalMax(value = "5.00", message = "GWA must be between 1.00 and 5.00")
        BigDecimal gpa,

        @Size(max = 255)
        String street,

        @Size(max = 100)
        String barangay,

        @Size(max = 10)
        String zipCode,

        @Size(max = 100)
        String middleName
) {
}
