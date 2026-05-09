package egov.scholarship.escholar.provider.repository;

import egov.scholarship.escholar.provider.model.ProviderProfile;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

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

    @Query(
            value = """
                    SELECT p FROM ProviderProfile p
                    JOIN FETCH p.user u
                    WHERE u.deleteStage <> :excludedStage
                    """,
            countQuery = """
                    SELECT COUNT(p) FROM ProviderProfile p
                    JOIN p.user u
                    WHERE u.deleteStage <> :excludedStage
                    """
    )
    Page<ProviderProfile> findAllWithUser(
            @Param("excludedStage") DeleteStage excludedStage,
            Pageable pageable
    );
}
