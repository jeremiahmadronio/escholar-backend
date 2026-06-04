package egov.scholarship.escholar.application.repository;

import egov.scholarship.escholar.application.model.ApplicationDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** Repository for managing uploaded requirement and TOR documents on applications. */
public interface ApplicationDocumentRepository extends JpaRepository<ApplicationDocument, Long> {

    /** Loads non-deleted documents for an application, placing TOR files before requirement files. */
    @Query("""
            SELECT d FROM ApplicationDocument d
            LEFT JOIN FETCH d.requirement r
            WHERE d.application.id = :applicationId
              AND d.deletedAt IS NULL
            ORDER BY d.docCategory DESC, d.uploadedAt ASC
            """)
    List<ApplicationDocument> findActiveByApplicationId(@Param("applicationId") Long applicationId);

    boolean existsByRequirementId(Long requirementId);
}
