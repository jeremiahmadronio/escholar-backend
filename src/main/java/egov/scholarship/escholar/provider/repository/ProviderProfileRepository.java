package egov.scholarship.escholar.provider.repository;

import egov.scholarship.escholar.provider.dto.ProviderSummaryResponse;
import egov.scholarship.escholar.provider.model.ProviderProfile;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProviderProfileRepository extends JpaRepository<ProviderProfile, Long> {

    @Query("""
            SELECT p FROM ProviderProfile p
            JOIN FETCH p.user u
            WHERE p.userId = :userId
              AND u.deleteStage <> :excludedStage
            """)
    Optional<ProviderProfile> findByUserIdWithUser(
            @Param("userId") Long userId,
            @Param("excludedStage") DeleteStage excludedStage
    );

    @Query("""
            SELECT p FROM ProviderProfile p
            JOIN FETCH p.user u
            WHERE p.userId = :userId
            """)
    Optional<ProviderProfile> findByUserIdWithUserAnyStage(@Param("userId") Long userId);

    @Query(
            value = """
                    SELECT p FROM ProviderProfile p
                    JOIN FETCH p.user u
                    WHERE u.deleteStage = :requiredStage
                      AND u.deletedAt IS NULL
                      AND u.status <> :excludedStatus
                    """,
            countQuery = """
                    SELECT COUNT(p) FROM ProviderProfile p
                    JOIN p.user u
                    WHERE u.deleteStage = :requiredStage
                      AND u.deletedAt IS NULL
                      AND u.status <> :excludedStatus
                    """
    )
    Page<ProviderProfile> findAllWithUser(
            @Param("requiredStage") DeleteStage requiredStage,
            @Param("excludedStatus") Status excludedStatus,
            Pageable pageable
    );

    @Query(
            value = """
                    SELECT new egov.scholarship.escholar.provider.dto.ProviderSummaryResponse(
                        p.userId,
                        p.logoUrl,
                        p.organizationName,
                        p.organizationType,
                        p.representativeName,
                        u.email,
                        COUNT(s.id),
                        p.createdAt,
                        u.status
                    )
                    FROM ProviderProfile p
                    JOIN p.user u
                    LEFT JOIN Scholarship s ON s.provider.userId = p.userId AND s.deletedAt IS NULL
                    WHERE u.deleteStage = :requiredStage
                      AND u.deletedAt IS NULL
                      AND u.status <> :excludedStatus
                      AND (:filterByStatus = false OR u.status IN :statuses)
                      AND (:filterBySearch = false
                           OR LOWER(p.organizationName) LIKE :searchPattern
                           OR LOWER(p.representativeName) LIKE :searchPattern
                           OR LOWER(u.email) LIKE :searchPattern)
                    GROUP BY p.userId, p.logoUrl, p.organizationName, p.organizationType,
                             p.representativeName, u.email, p.createdAt, u.status
                    """,
            countQuery = """
                    SELECT COUNT(p)
                    FROM ProviderProfile p
                    JOIN p.user u
                    WHERE u.deleteStage = :requiredStage
                      AND u.deletedAt IS NULL
                      AND u.status <> :excludedStatus
                      AND (:filterByStatus = false OR u.status IN :statuses)
                      AND (:filterBySearch = false
                           OR LOWER(p.organizationName) LIKE :searchPattern
                           OR LOWER(p.representativeName) LIKE :searchPattern
                           OR LOWER(u.email) LIKE :searchPattern)
                    """
    )
    Page<ProviderSummaryResponse> findProviderTablePage(
            @Param("requiredStage") DeleteStage requiredStage,
            @Param("excludedStatus") Status excludedStatus,
            @Param("filterByStatus") boolean filterByStatus,
            @Param("statuses") List<Status> statuses,
            @Param("filterBySearch") boolean filterBySearch,
            @Param("searchPattern") String searchPattern,
            Pageable pageable
    );
}
