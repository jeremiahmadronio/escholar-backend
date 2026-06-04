package egov.scholarship.escholar.application.repository;

import egov.scholarship.escholar.application.model.Application;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Status;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Repository for scholarship application queries, metrics, and status updates. */
@Repository
public interface ApplicationRepository extends JpaRepository<Application, Long> {

    /** Returns submission timestamps of active non-draft applications for admin reports. */
    @Query("""
            SELECT a.submittedAt
            FROM Application a
            JOIN a.student s
            JOIN s.user u
            JOIN a.scholarship sc
            JOIN sc.provider p
            JOIN p.user pu
            WHERE a.status <> 'DRAFT'
              AND a.submittedAt IS NOT NULL
              AND a.submittedAt >= :startAt
              AND a.submittedAt < :endExclusive
              AND u.deleteStage = :noneStage
              AND u.deletedAt IS NULL
              AND u.status <> :archiveStatus
              AND sc.deletedAt IS NULL
              AND pu.deleteStage = :noneStage
              AND pu.deletedAt IS NULL
              AND pu.status <> :archiveStatus
            ORDER BY a.submittedAt ASC
            """)
    List<LocalDateTime> findSubmittedTimestampsForReport(
            @Param("startAt") LocalDateTime startAt,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("noneStage") DeleteStage noneStage,
            @Param("archiveStatus") Status archiveStatus
    );

    /** Returns decision statuses and timestamps of reviewed applications for admin reports. */
    @Query("""
            SELECT a.status, a.reviewedAt
            FROM Application a
            JOIN a.student s
            JOIN s.user u
            JOIN a.scholarship sc
            JOIN sc.provider p
            JOIN p.user pu
            WHERE a.status IN ('APPROVED', 'REJECTED')
              AND a.reviewedAt IS NOT NULL
              AND a.reviewedAt >= :startAt
              AND a.reviewedAt < :endExclusive
              AND u.deleteStage = :noneStage
              AND u.deletedAt IS NULL
              AND u.status <> :archiveStatus
              AND sc.deletedAt IS NULL
              AND pu.deleteStage = :noneStage
              AND pu.deletedAt IS NULL
              AND pu.status <> :archiveStatus
            ORDER BY a.reviewedAt ASC
            """)
    List<Object[]> findReviewedTimestampsForReport(
            @Param("startAt") LocalDateTime startAt,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("noneStage") DeleteStage noneStage,
            @Param("archiveStatus") Status archiveStatus
    );

    /** Counts total and approved non-cancelled applications per scholarship for a provider. */
    @Query("""
            SELECT a.scholarship.id,
                   COUNT(a),
                   SUM(CASE WHEN a.status = 'APPROVED' THEN 1L ELSE 0L END)
            FROM Application a
            WHERE a.scholarship.provider.userId = :providerId
              AND a.scholarship.deletedAt IS NULL
              AND a.deletedAt IS NULL
              AND a.status NOT IN ('DRAFT', 'CANCELLED')
            GROUP BY a.scholarship.id
            """)
    List<Object[]> countApplicationMetricsByProvider(@Param("providerId") Long providerId);

    /** Counts approved applications per scholarship to compute remaining slots. */
    @Query("""
            SELECT a.scholarship.id,
                   SUM(CASE WHEN a.status = 'APPROVED' THEN 1L ELSE 0L END)
            FROM Application a
            WHERE a.scholarship.id IN :scholarshipIds
              AND a.status = 'APPROVED'
            GROUP BY a.scholarship.id
            """)
    List<Object[]> countApprovedSlotsByScholarshipIds(@Param("scholarshipIds") List<Long> scholarshipIds);

    boolean existsByScholarshipIdAndStudentUserIdAndDeletedAtIsNullAndStatusNot(
            Long scholarshipId,
            Long studentId,
            String status
    );

    /** Returns scholarship IDs where the student has an active, non-cancelled application. */
    @Query("SELECT a.scholarship.id FROM Application a WHERE a.student.userId = :studentId AND a.deletedAt IS NULL AND a.status <> 'CANCELLED'")
    Set<Long> findAppliedScholarshipIdsByStudentId(@Param("studentId") Long studentId);

    /** Loads a student's active applications along with scholarship and provider details. */
    @Query("""
            SELECT a FROM Application a
            JOIN FETCH a.scholarship s
            JOIN FETCH s.provider p
            WHERE a.student.userId = :studentId
              AND a.deletedAt IS NULL
              AND s.deletedAt IS NULL
            ORDER BY COALESCE(a.submittedAt, a.createdAt) DESC
            """)
    List<Application> findByStudentIdWithScholarship(@Param("studentId") Long studentId);

    /** Loads submitted applications for a provider, sorting FULL_MATCH entries first. */
    @Query("""
            SELECT a FROM Application a
            JOIN FETCH a.scholarship s
            JOIN FETCH a.student st
            JOIN FETCH st.user u
            WHERE s.provider.userId = :providerId
              AND a.deletedAt IS NULL
              AND s.deletedAt IS NULL
              AND a.status NOT IN ('DRAFT', 'CANCELLED')
            ORDER BY
              CASE WHEN a.matchPriority = 'FULL_MATCH' THEN 0 ELSE 1 END ASC,
              COALESCE(a.submittedAt, a.createdAt) DESC
            """)
    List<Application> findByProviderIdWithDetails(@Param("providerId") Long providerId);

    /** Loads a single application with full details only if it belongs to the given provider. */
    @Query("""
            SELECT a FROM Application a
            JOIN FETCH a.scholarship s
            JOIN FETCH s.provider p
            JOIN FETCH a.student st
            JOIN FETCH st.user u
            WHERE a.id = :applicationId
              AND p.userId = :providerId
              AND a.deletedAt IS NULL
              AND s.deletedAt IS NULL
            """)
    Optional<Application> findByIdForProvider(
            @Param("applicationId") Long applicationId,
            @Param("providerId") Long providerId
    );

    /** Closes all pending applications for a provider's scholarships when the provider is archived or removed. */
    @Modifying
    @Query("""
            UPDATE Application a
            SET a.status = 'CLOSED',
                a.reviewedAt = :now,
                a.reviewRemarks = COALESCE(a.reviewRemarks, :remarks)
            WHERE a.scholarship.provider.userId = :providerId
              AND a.deletedAt IS NULL
              AND a.status IN ('PENDING', 'SUBMITTED', 'UNDER_REVIEW')
            """)
    int closePendingApplicationsForProvider(
            @Param("providerId") Long providerId,
            @Param("now") LocalDateTime now,
            @Param("remarks") String remarks
    );
}
