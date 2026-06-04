package egov.scholarship.escholar.shared.audit.repository;

import egov.scholarship.escholar.shared.audit.dto.AuditLogSummaryResponse;
import egov.scholarship.escholar.shared.audit.model.AuditLog;
import egov.scholarship.escholar.shared.enums.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Repository for querying system audit trail records. */
@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    /** Returns a paginated audit log table with optional role and keyword search filters. */
    @Query(
            value = """
                    SELECT new egov.scholarship.escholar.shared.audit.dto.AuditLogSummaryResponse(
                        a.id,
                        CASE
                            WHEN sp.userId IS NOT NULL THEN TRIM(CONCAT(sp.firstName, ' ', sp.lastName))
                            WHEN pp.userId IS NOT NULL THEN pp.representativeName
                            WHEN act.username IS NOT NULL AND act.username <> '' THEN act.username
                            ELSE a.actorLabel
                        END,
                        COALESCE(act.email, a.actorLabel),
                        a.actorRole,
                        a.action,
                        a.entityType,
                        a.entityId,
                        a.remarks,
                        a.ipAddress,
                        a.createdAt
                    )
                    FROM AuditLog a
                    LEFT JOIN a.actor act
                    LEFT JOIN StudentProfile sp ON sp.userId = act.id
                    LEFT JOIN ProviderProfile pp ON pp.userId = act.id
                    WHERE (:filterByRole = false OR a.actorRole = :actorRole)
                      AND (:filterBySearch = false
                           OR LOWER(COALESCE(a.actorLabel, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(act.email, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(act.username, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(sp.firstName, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(sp.lastName, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(pp.representativeName, '')) LIKE :searchPattern
                           OR LOWER(a.action) LIKE :searchPattern
                           OR LOWER(COALESCE(a.remarks, '')) LIKE :searchPattern
                           OR LOWER(a.entityType) LIKE :searchPattern)
                    """,
            countQuery = """
                    SELECT COUNT(a)
                    FROM AuditLog a
                    LEFT JOIN a.actor act
                    LEFT JOIN StudentProfile sp ON sp.userId = act.id
                    LEFT JOIN ProviderProfile pp ON pp.userId = act.id
                    WHERE (:filterByRole = false OR a.actorRole = :actorRole)
                      AND (:filterBySearch = false
                           OR LOWER(COALESCE(a.actorLabel, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(act.email, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(act.username, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(sp.firstName, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(sp.lastName, '')) LIKE :searchPattern
                           OR LOWER(COALESCE(pp.representativeName, '')) LIKE :searchPattern
                           OR LOWER(a.action) LIKE :searchPattern
                           OR LOWER(COALESCE(a.remarks, '')) LIKE :searchPattern
                           OR LOWER(a.entityType) LIKE :searchPattern)
                    """
    )
    Page<AuditLogSummaryResponse> findAuditLogTablePage(
            @Param("filterByRole") boolean filterByRole,
            @Param("actorRole") Role actorRole,
            @Param("filterBySearch") boolean filterBySearch,
            @Param("searchPattern") String searchPattern,
            Pageable pageable
    );

    /** Returns recent audit log entries where the user is either the actor or the target entity. */
    @Query("""
            SELECT new egov.scholarship.escholar.shared.audit.dto.AuditLogSummaryResponse(
                a.id,
                CASE
                    WHEN sp.userId IS NOT NULL THEN TRIM(CONCAT(sp.firstName, ' ', sp.lastName))
                    WHEN pp.userId IS NOT NULL THEN pp.representativeName
                    WHEN act.username IS NOT NULL AND act.username <> '' THEN act.username
                    ELSE a.actorLabel
                END,
                COALESCE(act.email, a.actorLabel),
                a.actorRole,
                a.action,
                a.entityType,
                a.entityId,
                a.remarks,
                a.ipAddress,
                a.createdAt
            )
            FROM AuditLog a
            LEFT JOIN a.actor act
            LEFT JOIN StudentProfile sp ON sp.userId = act.id
            LEFT JOIN ProviderProfile pp ON pp.userId = act.id
            WHERE act.id = :userId
               OR (a.entityType = 'PROVIDER' AND a.entityId = :userId)
               OR (a.entityType = 'USER' AND a.entityId = :userId)
            ORDER BY a.createdAt DESC
            """)
    List<AuditLogSummaryResponse> findByActorOrTargetUserId(@Param("userId") Long userId, Pageable pageable);
}
