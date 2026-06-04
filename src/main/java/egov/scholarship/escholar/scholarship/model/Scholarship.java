package egov.scholarship.escholar.scholarship.model;

import egov.scholarship.escholar.provider.model.ProviderProfile;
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
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Represents a scholarship program created and managed by a provider. */
@Entity
@Table(
        name = "scholarships",
        indexes = {
                @Index(name = "idx_scholarships_provider_id", columnList = "provider_id"),
                @Index(name = "idx_scholarships_status", columnList = "status"),
                @Index(name = "idx_scholarships_application_dates", columnList = "application_start, application_end")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Scholarship {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Provider organization offering this scholarship. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_id", nullable = false)
    private ProviderProfile provider;

    @Column(length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "slots_available")
    private Integer slotsAvailable;

    @Column(name = "application_start")
    private LocalDate applicationStart;

    @Column(name = "application_end")
    private LocalDate applicationEnd;

    @Column(name = "tuition_subsidy", precision = 12, scale = 2)
    private BigDecimal tuitionSubsidy;

    @Column(name = "monthly_allowance", precision = 12, scale = 2)
    private BigDecimal monthlyAllowance;

    @Column(name = "book_allowance", precision = 12, scale = 2)
    private BigDecimal bookAllowance;

    @Column(name = "enforce_min_gwa", nullable = false)
    private Boolean enforceMinGwa = false;

    @Column(name = "min_gwa", precision = 4, scale = 2)
    private BigDecimal minGwa;

    @Column(name = "max_household_income", precision = 12, scale = 2)
    private BigDecimal maxHouseholdIncome;

    @Column(name = "year_level", nullable = false, length = 30)
    private String yearLevel = "ANY";

    @Column(name = "residency_type", nullable = false, length = 20)
    private String residencyType = "NATIONWIDE";

    @Column(name = "residency_psgc_code", length = 20)
    private String residencyPsgcCode;

    /** Publication status such as DRAFT, PUBLISHED, CLOSED, or ARCHIVED. */
    @Column(nullable = false, length = 20)
    private String status = "DRAFT";

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    @CreationTimestamp
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    @UpdateTimestamp
    private LocalDateTime updatedAt;

    /** Timestamp set when the scholarship is soft-deleted. */
    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;
}