package egov.scholarship.escholar.application.repository;

import egov.scholarship.escholar.application.model.ApplicationEssayAnswer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Repository for storing and loading student essay responses. */
@Repository
public interface ApplicationEssayAnswerRepository extends JpaRepository<ApplicationEssayAnswer, Long> {

    /** Loads essay responses for an application ordered by prompt sort order. */
    @Query("""
            SELECT e FROM ApplicationEssayAnswer e
            JOIN FETCH e.prompt p
            WHERE e.application.id = :applicationId
            ORDER BY p.sortOrder ASC
            """)
    List<ApplicationEssayAnswer> findByApplicationIdWithPrompt(@Param("applicationId") Long applicationId);

    boolean existsByPromptId(Long promptId);
}
