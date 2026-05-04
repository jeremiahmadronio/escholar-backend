package egov.scholarship.escholar.scholarship.repository;

import egov.scholarship.escholar.scholarship.model.ScholarshipEssayPrompt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ScholarshipEssayPromptRepository extends JpaRepository<ScholarshipEssayPrompt, Long> {
}
