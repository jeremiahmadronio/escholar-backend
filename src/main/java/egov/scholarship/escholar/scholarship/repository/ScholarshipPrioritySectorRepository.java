package egov.scholarship.escholar.scholarship.repository;

import egov.scholarship.escholar.scholarship.model.ScholarshipPrioritySector;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Repository for managing priority sectors attached to scholarships. */
@Repository
public interface ScholarshipPrioritySectorRepository extends JpaRepository<ScholarshipPrioritySector, Long> {
    List<ScholarshipPrioritySector> findByScholarshipId(Long scholarshipId);
    void deleteByScholarshipId(Long scholarshipId);
}
