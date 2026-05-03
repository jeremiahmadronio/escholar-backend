package egov.scholarship.escholar.scholarship.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ScholarshipEssayPrompt extends JpaRepository<ScholarshipEssayPrompt, Long> {
}
