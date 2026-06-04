package egov.scholarship.escholar.application.model;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.scholarship.model.Scholarship;
import egov.scholarship.escholar.student.model.StudentProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Tracks a student scholarship application, TOR check results, review decision, and grant coordination. */
@Entity
@Table(
        name = "applications",
        indexes = {
                @Index(name = "idx_applications_student_id", columnList = "student_id"),
                @Index(name = "idx_applications_scholarship_status", columnList = "scholarship_id, status"),
                @Index(name = "idx_applications_reviewed_by", columnList = "reviewed_by")
        },
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_application_active",
                        columnNames = {"scholarship_id", "student_id"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Application {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Scholarship program being applied for. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scholarship_id", nullable = false)
    private Scholarship scholarship;

    /** Student applicant who submitted this application. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private StudentProfile student;

    /** Current application status such as DRAFT, PENDING, APPROVED, REJECTED, or CANCELLED. */
    @Column(nullable = false, length = 20)
    private String status = "DRAFT";

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "student_gwa", precision = 4, scale = 2)
    private BigDecimal studentGwa;

    @Column(name = "extracted_gwa", precision = 4, scale = 2)
    private BigDecimal extractedGwa;

    /** Result of comparing the TOR GWA against the scholarship and student profile. */
    @Column(name = "gwa_check_status", nullable = false, length = 20)
    private String gwaCheckStatus = "PENDING_CHECK";

    @Column(name = "gwa_check_notes", length = 255)
    private String gwaCheckNotes;

    @Column(name = "gwa_checked_at")
    private LocalDateTime gwaCheckedAt;

    @Column(name = "extracted_name", length = 200)
    private String extractedName;

    @Column(name = "extracted_school", length = 200)
    private String extractedSchool;

    @Column(name = "extracted_course", length = 150)
    private String extractedCourse;

    @Column(name = "extracted_year_level", length = 50)
    private String extractedYearLevel;

    /** Priority flag set by TOR verification such as FULL_MATCH or NEEDS_REVIEW. */
    @Column(name = "match_priority", nullable = false, length = 20)
    private String matchPriority = "NEEDS_REVIEW";

    /** Provider user who reviewed and decided on this application. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "review_remarks", columnDefinition = "TEXT")
    private String reviewRemarks;

    @Column(name = "provider_notice", columnDefinition = "TEXT")
    private String providerNotice;

    @Column(name = "provider_notice_sent_at")
    private LocalDateTime providerNoticeSentAt;

    @Column(name = "scholar_contact_number", length = 50)
    private String scholarContactNumber;

    @Column(name = "scholar_contact_channel", length = 120)
    private String scholarContactChannel;

    @Column(name = "scholar_contact_notes", length = 500)
    private String scholarContactNotes;

    @Column(name = "scholar_contact_submitted_at")
    private LocalDateTime scholarContactSubmittedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    @CreationTimestamp
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    @UpdateTimestamp
    private LocalDateTime updatedAt;

    /** Timestamp set when the application is soft-deleted. */
    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;
}