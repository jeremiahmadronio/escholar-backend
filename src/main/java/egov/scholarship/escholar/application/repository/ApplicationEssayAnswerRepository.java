package egov.scholarship.escholar.application.repository;

import egov.scholarship.escholar.application.model.ApplicationEssayAnswer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ApplicationEssayAnswerRepository extends JpaRepository<ApplicationEssayAnswer, Long> {
}
