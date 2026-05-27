package egov.scholarship.escholar.application.repository;

import egov.scholarship.escholar.application.model.ApplicationDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ApplicationDocumentRepository extends JpaRepository<ApplicationDocument, Long> {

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
