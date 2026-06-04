package egov.scholarship.escholar.student.model;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.shared.security.AesLocalDateConverter;
import egov.scholarship.escholar.shared.security.AesStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Stores personal, contact, and academic details for a student account. */
@Entity
@Table(name = "student_profiles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class StudentProfile {

    @Id
    @Column(name = "user_id")
    private Long userId;

    /** User account linked to this student profile. */
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "middle_name", length = 100)
    private String middleName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @Column(name = "suffix", length = 20)
    private String suffix;

    /** Encrypted date of birth. */
    @Convert(converter = AesLocalDateConverter.class)
    @Column(name = "birthdate", length = 255)
    private LocalDate birthdate;

    /** Encrypted mobile or contact number. */
    @Convert(converter = AesStringConverter.class)
    @Column(name = "contact_no", length = 255)
    private String contactNo;

    /** Encrypted street address line. */
    @Convert(converter = AesStringConverter.class)
    @Column(name = "street", length = 512)
    private String street;

    @Column(name = "barangay", length = 100)
    private String barangay;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "province", length = 100)
    private String province;

    @Column(name = "zip_code", length = 10)
    private String zipCode;

    @Column(name = "school", length = 200)
    private String school;

    @Column(name = "course", length = 150)
    private String course;

    @Column(name = "year_level", length = 20)
    private String yearLevel;

    @Column(name = "gpa", precision = 4, scale = 2)
    private BigDecimal gpa;

    @Column(name = "photo_url", length = 255)
    private String photoUrl;

    @Column(name = "created_at", nullable = false, updatable = false)
    @CreationTimestamp
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    @UpdateTimestamp
    private LocalDateTime updatedAt;
}