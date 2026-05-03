package egov.scholarship.escholar.scholarship.repository;

import egov.scholarship.escholar.scholarship.model.ScholarshipRequirement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ScholarshipRequirementRepository extends JpaRepository<ScholarshipRequirement, Long> {
}
