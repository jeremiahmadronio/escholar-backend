package egov.scholarship.escholar.application.model;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.scholarship.model.ScholarshipRequirement;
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

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "application_documents",
        indexes = {
                @Index(name = "idx_app_documents_application_id", columnList = "application_id"),
                @Index(name = "idx_app_documents_requirement_id", columnList = "requirement_id")
        },
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_application_document_active",
                        columnNames = {"application_id", "requirement_id"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ApplicationDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requirement_id")
    private ScholarshipRequirement requirement;

    @Column(name = "doc_category", nullable = false, length = 30)
    private String docCategory = "REQUIREMENT";

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "file_path", nullable = false, length = 255)
    private String filePath;

    @Column(name = "mime_type", length = 100)
    private String mimeType;

    @Column(name = "file_size_bytes", nullable = false)
    private Long fileSizeBytes;

    @Column(name = "extraction_status", nullable = false, length = 20)
    private String extractionStatus = "NOT_APPLICABLE";

    @Column(name = "extracted_gwa", precision = 4, scale = 2)
    private BigDecimal extractedGwa;

    @Column(name = "extraction_notes", length = 255)
    private String extractionNotes;

    @Column(name = "extracted_at")
    private LocalDateTime extractedAt;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    @CreationTimestamp
    private LocalDateTime uploadedAt;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deleted_by")
    private User deletedBy;
}