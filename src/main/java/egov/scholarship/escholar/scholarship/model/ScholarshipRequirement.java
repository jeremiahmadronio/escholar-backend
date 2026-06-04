package egov.scholarship.escholar.scholarship.model;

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

/** Defines a required document for a scholarship program. */
@Entity
@Table(
        name = "scholarship_requirements",
        indexes = {
                @Index(name = "idx_scholarship_req_order", columnList = "scholarship_id, sort_order")
        },
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_requirement_doc",
                        columnNames = {"scholarship_id", "doc_code"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ScholarshipRequirement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Scholarship program that requires this document. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scholarship_id", nullable = false)
    private Scholarship scholarship;

    @Column(name = "doc_code", length = 50)
    private String docCode;

    @Column(nullable = false, length = 150)
    private String label;

    @Column(name = "is_custom", nullable = false)
    private Boolean isCustom = false;

    @Column(name = "allowed_types", nullable = false, length = 100)
    private String allowedTypes = "PDF,IMAGE";

    @Column(name = "max_size_mb", nullable = false)
    private Integer maxSizeMb = 10;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;
}