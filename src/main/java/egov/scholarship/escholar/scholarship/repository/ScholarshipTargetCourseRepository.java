package egov.scholarship.escholar.scholarship.repository;

import egov.scholarship.escholar.scholarship.model.ScholarshipTargetCourse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** Repository for managing target course groups attached to scholarships. */
@Repository
public interface ScholarshipTargetCourseRepository extends JpaRepository<ScholarshipTargetCourse, Long> {
    List<ScholarshipTargetCourse> findByScholarshipId(Long scholarshipId);
    List<ScholarshipTargetCourse> findByScholarshipIdIn(Collection<Long> scholarshipIds);
    void deleteByScholarshipId(Long scholarshipId);
}
