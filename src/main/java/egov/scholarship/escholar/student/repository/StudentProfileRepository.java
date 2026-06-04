package egov.scholarship.escholar.student.repository;

import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.student.dto.StudentSummaryResponse;
import egov.scholarship.escholar.student.model.StudentProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** Repository for student profile queries and admin student table pagination. */
@Repository
public interface StudentProfileRepository extends JpaRepository<StudentProfile, Long> {

    /** Loads a student profile with its user account while excluding a specific delete stage. */
    @Query("""
            SELECT sp FROM StudentProfile sp
            JOIN FETCH sp.user u
            WHERE sp.userId = :userId
              AND u.role = :studentRole
              AND u.deleteStage <> :excludedStage
            """)
    Optional<StudentProfile> findByUserIdWithUser(
            @Param("userId") Long userId,
            @Param("studentRole") Role studentRole,
            @Param("excludedStage") DeleteStage excludedStage
    );

    /** Loads a student profile with its user account regardless of delete stage. */
    @Query("""
            SELECT sp FROM StudentProfile sp
            JOIN FETCH sp.user u
            WHERE sp.userId = :userId
              AND u.role = :studentRole
            """)
    Optional<StudentProfile> findByUserIdWithUserAnyStage(
            @Param("userId") Long userId,
            @Param("studentRole") Role studentRole
    );

    /** Returns a paginated list of non-archived students with optional login-method and search filters. */
    @Query(
            value = """
                    SELECT new egov.scholarship.escholar.student.dto.StudentSummaryResponse(
                        sp.userId,
                        sp.firstName,
                        sp.middleName,
                        sp.lastName,
                        u.email,
                        sp.photoUrl,
                        COUNT(oa.id),
                        u.createdAt,
                        u.lastLoginAt,
                        u.status
                    )
                    FROM StudentProfile sp
                    JOIN sp.user u
                    LEFT JOIN UserOauthAccount oa ON oa.user.id = u.id
                    WHERE u.role = :studentRole
                      AND u.deleteStage = :requiredStage
                      AND u.deletedAt IS NULL
                      AND u.status <> :excludedStatus
                      AND (:loginMethodFilter = 'ALL'
                           OR (:loginMethodFilter = 'GOOGLE' AND oa.id IS NOT NULL)
                           OR (:loginMethodFilter = 'MANUAL' AND oa.id IS NULL))
                      AND (:filterBySearch = false
                           OR LOWER(sp.firstName) LIKE :searchPattern
                           OR LOWER(sp.lastName) LIKE :searchPattern
                           OR LOWER(CONCAT(sp.firstName, ' ', sp.lastName)) LIKE :searchPattern
                           OR LOWER(u.email) LIKE :searchPattern)
                    GROUP BY sp.userId, sp.firstName, sp.middleName, sp.lastName,
                             u.email, sp.photoUrl, u.createdAt, u.lastLoginAt, u.status
                    """,
            countQuery = """
                    SELECT COUNT(DISTINCT sp.userId)
                    FROM StudentProfile sp
                    JOIN sp.user u
                    LEFT JOIN UserOauthAccount oa ON oa.user.id = u.id
                    WHERE u.role = :studentRole
                      AND u.deleteStage = :requiredStage
                      AND u.deletedAt IS NULL
                      AND u.status <> :excludedStatus
                      AND (:loginMethodFilter = 'ALL'
                           OR (:loginMethodFilter = 'GOOGLE' AND oa.id IS NOT NULL)
                           OR (:loginMethodFilter = 'MANUAL' AND oa.id IS NULL))
                      AND (:filterBySearch = false
                           OR LOWER(sp.firstName) LIKE :searchPattern
                           OR LOWER(sp.lastName) LIKE :searchPattern
                           OR LOWER(CONCAT(sp.firstName, ' ', sp.lastName)) LIKE :searchPattern
                           OR LOWER(u.email) LIKE :searchPattern)
                    """
    )
    Page<StudentSummaryResponse> findStudentTablePage(
            @Param("studentRole") Role studentRole,
            @Param("requiredStage") DeleteStage requiredStage,
            @Param("excludedStatus") Status excludedStatus,
            @Param("loginMethodFilter") String loginMethodFilter,
            @Param("filterBySearch") boolean filterBySearch,
            @Param("searchPattern") String searchPattern,
            Pageable pageable
    );
}
