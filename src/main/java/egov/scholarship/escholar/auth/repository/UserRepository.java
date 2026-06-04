package egov.scholarship.escholar.auth.repository;

import egov.scholarship.escholar.admin.dto.AdminDashboardOverviewResponse.DashboardCounts;
import egov.scholarship.escholar.admin.dto.AdminDashboardOverviewResponse.RecentAccountItem;
import egov.scholarship.escholar.archive.dto.ArchiveAccountSummaryResponse;
import egov.scholarship.escholar.archive.dto.ArchiveStatsResponse;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Repository for user account lookups, archive queries, and dashboard aggregations. */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndDeleteStageNot(String email, DeleteStage deleteStage);
    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByUsernameIgnoreCaseAndDeleteStageNot(String username, DeleteStage deleteStage);
    boolean existsByRole(Role role);
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByEmailIgnoreCaseAndDeleteStageNot(String email, DeleteStage deleteStage);

    /** Aggregates counts of archived and soft-deleted accounts for the archive summary cards. */
    @Query("""
            SELECT new egov.scholarship.escholar.archive.dto.ArchiveStatsResponse(
                SUM(CASE WHEN u.deleteStage = :noneStage AND u.deletedAt IS NULL AND u.status = :archiveStatus THEN 1L ELSE 0L END),
                SUM(CASE WHEN u.deleteStage = :softDeleteStage THEN 1L ELSE 0L END),
                SUM(CASE WHEN u.deleteStage = :noneStage AND u.deletedAt IS NULL AND u.status = :archiveStatus AND u.updatedAt >= :startOfMonth THEN 1L ELSE 0L END),
                SUM(CASE WHEN (u.deleteStage = :softDeleteStage AND u.deletedAt >= :startOfMonth)
                           OR (u.deleteStage = :hardDeleteStage AND COALESCE(u.purgedAt, u.deletedAt) >= :startOfMonth) THEN 1L ELSE 0L END)
            )
            FROM User u
            WHERE u.role IN (:providerRole, :studentRole)
              AND (u.deleteStage IN (:softDeleteStage, :hardDeleteStage)
                   OR (u.deleteStage = :noneStage AND u.deletedAt IS NULL AND u.status = :archiveStatus))
            """)
    ArchiveStatsResponse getArchiveStats(
            @Param("providerRole") Role providerRole,
            @Param("studentRole") Role studentRole,
            @Param("noneStage") DeleteStage noneStage,
            @Param("softDeleteStage") DeleteStage softDeleteStage,
            @Param("hardDeleteStage") DeleteStage hardDeleteStage,
            @Param("archiveStatus") Status archiveStatus,
            @Param("startOfMonth") LocalDateTime startOfMonth
    );

    /** Returns a paginated list of archived or soft-deleted provider and student accounts. */
    @Query(
            value = """
                    SELECT new egov.scholarship.escholar.archive.dto.ArchiveAccountSummaryResponse(
                        u.id,
                        u.role,
                        CASE
                            WHEN u.role = :providerRole THEN pp.organizationName
                            WHEN u.role = :studentRole THEN TRIM(CONCAT(COALESCE(sp.firstName, ''), ' ', COALESCE(sp.lastName, '')))
                            ELSE u.email
                        END,
                        u.email,
                        CASE
                            WHEN u.role = :providerRole THEN pp.logoUrl
                            WHEN u.role = :studentRole THEN sp.photoUrl
                            ELSE NULL
                        END,
                        u.deleteStage,
                        u.deletedAt,
                        u.updatedAt
                    )
                    FROM User u
                    LEFT JOIN ProviderProfile pp ON pp.userId = u.id
                    LEFT JOIN StudentProfile sp ON sp.userId = u.id
                    WHERE u.role IN (:providerRole, :studentRole)
                      AND (u.deleteStage = :softDeleteStage
                           OR (u.deleteStage = :noneStage AND u.deletedAt IS NULL AND u.status = :archiveStatus))
                      AND (:stateFilter = 'ALL'
                           OR (:stateFilter = 'ARCHIVED' AND u.deleteStage = :noneStage AND u.status = :archiveStatus)
                           OR (:stateFilter = 'RECENTLY_DELETED' AND u.deleteStage = :softDeleteStage))
                      AND (:filterBySearch = false
                           OR LOWER(u.email) LIKE :searchPattern
                           OR LOWER(COALESCE(pp.organizationName, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(sp.firstName, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(sp.lastName, '')) LIKE :searchPattern)
                    """,
            countQuery = """
                    SELECT COUNT(u)
                    FROM User u
                    LEFT JOIN ProviderProfile pp ON pp.userId = u.id
                    LEFT JOIN StudentProfile sp ON sp.userId = u.id
                    WHERE u.role IN (:providerRole, :studentRole)
                      AND (u.deleteStage = :softDeleteStage
                           OR (u.deleteStage = :noneStage AND u.deletedAt IS NULL AND u.status = :archiveStatus))
                      AND (:stateFilter = 'ALL'
                           OR (:stateFilter = 'ARCHIVED' AND u.deleteStage = :noneStage AND u.status = :archiveStatus)
                           OR (:stateFilter = 'RECENTLY_DELETED' AND u.deleteStage = :softDeleteStage))
                      AND (:filterBySearch = false
                           OR LOWER(u.email) LIKE :searchPattern
                           OR LOWER(COALESCE(pp.organizationName, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(sp.firstName, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(sp.lastName, '')) LIKE :searchPattern)
                    """
    )
    Page<ArchiveAccountSummaryResponse> findArchiveTablePage(
            @Param("providerRole") Role providerRole,
            @Param("studentRole") Role studentRole,
            @Param("noneStage") DeleteStage noneStage,
            @Param("softDeleteStage") DeleteStage softDeleteStage,
            @Param("archiveStatus") Status archiveStatus,
            @Param("stateFilter") String stateFilter,
            @Param("filterBySearch") boolean filterBySearch,
            @Param("searchPattern") String searchPattern,
            Pageable pageable
    );

    /** Marks expired soft-deleted accounts as hard-deleted and inactive. */
    @Modifying
    @Query("""
            UPDATE User u
            SET u.deleteStage = :hardDeleteStage,
                u.status = :inactiveStatus,
                u.purgedAt = :now,
                u.updatedAt = :now
            WHERE u.deleteStage = :softDeleteStage
              AND u.deletedAt IS NOT NULL
              AND u.deletedAt <= :cutoff
            """)
    int purgeExpiredSoftDeletedUsers(
            @Param("softDeleteStage") DeleteStage softDeleteStage,
            @Param("hardDeleteStage") DeleteStage hardDeleteStage,
            @Param("inactiveStatus") Status inactiveStatus,
            @Param("cutoff") LocalDateTime cutoff,
            @Param("now") LocalDateTime now
    );

    /** Returns creation timestamps of active users within a date range for registration trend charts. */
    @Query("""
            SELECT u.role, u.createdAt
            FROM User u
            WHERE u.role IN :roles
              AND u.deleteStage = :noneStage
              AND u.deletedAt IS NULL
              AND u.status <> :archiveStatus
              AND u.createdAt >= :startAt
              AND u.createdAt < :endExclusive
            ORDER BY u.createdAt ASC
            """)
    List<Object[]> findActiveRegistrationTimestamps(
            @Param("roles") Collection<Role> roles,
            @Param("noneStage") DeleteStage noneStage,
            @Param("archiveStatus") Status archiveStatus,
            @Param("startAt") LocalDateTime startAt,
            @Param("endExclusive") LocalDateTime endExclusive
    );

    /** Counts active, non-deleted users matching the given roles. */
    @Query("""
            SELECT COUNT(u)
            FROM User u
            WHERE u.role IN :roles
              AND u.deleteStage = :noneStage
              AND u.deletedAt IS NULL
              AND u.status = :activeStatus
            """)
    long countActiveUsersByRoles(
            @Param("roles") Collection<Role> roles,
            @Param("noneStage") DeleteStage noneStage,
            @Param("activeStatus") Status activeStatus
    );

    /** Computes total and active provider, student, archive, and soft-delete counts for the admin dashboard. */
    @Query("""
            SELECT new egov.scholarship.escholar.admin.dto.AdminDashboardOverviewResponse$DashboardCounts(
                SUM(CASE WHEN u.role = :providerRole AND u.deleteStage = :noneStage AND u.deletedAt IS NULL AND u.status <> :archiveStatus THEN 1L ELSE 0L END),
                SUM(CASE WHEN u.role = :providerRole AND u.deleteStage = :noneStage AND u.deletedAt IS NULL AND u.status = :activeStatus THEN 1L ELSE 0L END),
                SUM(CASE WHEN u.role = :studentRole AND u.deleteStage = :noneStage AND u.deletedAt IS NULL AND u.status <> :archiveStatus THEN 1L ELSE 0L END),
                SUM(CASE WHEN u.role = :studentRole AND u.deleteStage = :noneStage AND u.deletedAt IS NULL AND u.status = :activeStatus THEN 1L ELSE 0L END),
                SUM(CASE WHEN u.role IN (:providerRole, :studentRole) AND u.deleteStage = :noneStage AND u.deletedAt IS NULL AND u.status = :archiveStatus THEN 1L ELSE 0L END),
                SUM(CASE WHEN u.role IN (:providerRole, :studentRole) AND u.deleteStage = :softDeleteStage THEN 1L ELSE 0L END)
            )
            FROM User u
            """)
    DashboardCounts getDashboardCounts(
            @Param("providerRole") Role providerRole,
            @Param("studentRole") Role studentRole,
            @Param("noneStage") DeleteStage noneStage,
            @Param("softDeleteStage") DeleteStage softDeleteStage,
            @Param("activeStatus") Status activeStatus,
            @Param("archiveStatus") Status archiveStatus
    );

    /** Returns the most recently created active provider and student accounts. */
    @Query("""
            SELECT new egov.scholarship.escholar.admin.dto.AdminDashboardOverviewResponse$RecentAccountItem(
                u.id,
                u.role,
                CASE
                    WHEN u.role = :providerRole THEN pp.organizationName
                    WHEN u.role = :studentRole THEN TRIM(CONCAT(COALESCE(sp.firstName, ''), ' ', COALESCE(sp.lastName, '')))
                    ELSE u.email
                END,
                u.email,
                CASE
                    WHEN u.role = :providerRole THEN pp.logoUrl
                    WHEN u.role = :studentRole THEN sp.photoUrl
                    ELSE NULL
                END,
                u.status,
                u.createdAt
            )
            FROM User u
            LEFT JOIN ProviderProfile pp ON pp.userId = u.id
            LEFT JOIN StudentProfile sp ON sp.userId = u.id
            WHERE u.role IN (:providerRole, :studentRole)
              AND u.deleteStage = :noneStage
              AND u.deletedAt IS NULL
              AND u.status <> :archiveStatus
            ORDER BY u.createdAt DESC
            """)
    List<RecentAccountItem> findRecentActiveAccounts(
            @Param("providerRole") Role providerRole,
            @Param("studentRole") Role studentRole,
            @Param("noneStage") DeleteStage noneStage,
            @Param("archiveStatus") Status archiveStatus,
            Pageable pageable
    );
}
