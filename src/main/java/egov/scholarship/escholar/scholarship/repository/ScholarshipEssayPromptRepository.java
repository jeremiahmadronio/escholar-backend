package egov.scholarship.escholar.scholarship.repository;

import egov.scholarship.escholar.scholarship.model.ScholarshipEssayPrompt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Repository for managing essay prompts attached to scholarships. */
@Repository
public interface ScholarshipEssayPromptRepository extends JpaRepository<ScholarshipEssayPrompt, Long> {
    List<ScholarshipEssayPrompt> findByScholarshipIdOrderBySortOrderAsc(Long scholarshipId);
    void deleteByScholarshipId(Long scholarshipId);
}
