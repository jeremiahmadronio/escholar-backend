package egov.scholarship.escholar.scholarship.repository;

import egov.scholarship.escholar.scholarship.model.ScholarshipRequirement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Repository for managing required document definitions per scholarship. */
@Repository
public interface ScholarshipRequirementRepository extends JpaRepository<ScholarshipRequirement, Long> {
    List<ScholarshipRequirement> findByScholarshipIdOrderBySortOrderAsc(Long scholarshipId);
    void deleteByScholarshipId(Long scholarshipId);
}
