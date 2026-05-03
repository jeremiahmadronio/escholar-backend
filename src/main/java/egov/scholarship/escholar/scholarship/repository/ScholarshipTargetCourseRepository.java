package egov.scholarship.escholar.scholarship.repository;

import egov.scholarship.escholar.scholarship.model.ScholarshipTargetCourse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ScholarshipTargetCourseRepository extends JpaRepository<ScholarshipTargetCourse, Long> {
}
