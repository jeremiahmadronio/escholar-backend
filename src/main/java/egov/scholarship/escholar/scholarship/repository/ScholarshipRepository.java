package egov.scholarship.escholar.scholarship.repository;

import egov.scholarship.escholar.scholarship.model.Scholarship;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Status;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Repository for querying and managing scholarship program records. */
@Repository
public interface ScholarshipRepository extends JpaRepository<Scholarship, Long> {

    List<Scholarship> findByProviderUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(Long providerId);

    Optional<Scholarship> findByIdAndProviderUserIdAndDeletedAtIsNull(Long id, Long providerId);

    /** Returns all published, non-deleted scholarships from active non-archived providers. */
    @Query("""
            SELECT s
            FROM Scholarship s
            JOIN FETCH s.provider p
            JOIN p.user pu
            WHERE s.deletedAt IS NULL
              AND s.status = 'PUBLISHED'
              AND pu.deleteStage = :noneStage
              AND pu.deletedAt IS NULL
              AND pu.status <> :archiveStatus
            ORDER BY s.publishedAt DESC, s.createdAt DESC
            """)
    List<Scholarship> findAllActivePublishedScholarships(
            @Param("noneStage") DeleteStage noneStage,
            @Param("archiveStatus") Status archiveStatus
    );

    /** Counts all published, non-deleted scholarships from active non-archived providers. */
    @Query("""
            SELECT COUNT(s)
            FROM Scholarship s
            JOIN s.provider p
            JOIN p.user pu
            WHERE s.deletedAt IS NULL
              AND s.status = 'PUBLISHED'
              AND pu.deleteStage = :noneStage
              AND pu.deletedAt IS NULL
              AND pu.status <> :archiveStatus
            """)
    long countActivePublishedScholarships(
            @Param("noneStage") DeleteStage noneStage,
            @Param("archiveStatus") Status archiveStatus
    );
}
