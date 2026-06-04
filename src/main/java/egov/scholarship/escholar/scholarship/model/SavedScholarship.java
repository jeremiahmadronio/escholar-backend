package egov.scholarship.escholar.scholarship.model;

import egov.scholarship.escholar.auth.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Tracks a scholarship program bookmarked by a student. */
@Entity
@Table(
        name = "saved_scholarships",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_saved_scholarship_student",
                        columnNames = {"student_id", "scholarship_id"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class SavedScholarship {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Student user who saved the scholarship. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    /** Bookmarked scholarship program. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scholarship_id", nullable = false)
    private Scholarship scholarship;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public SavedScholarship(User student, Scholarship scholarship) {
        this.student = student;
        this.scholarship = scholarship;
    }

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
