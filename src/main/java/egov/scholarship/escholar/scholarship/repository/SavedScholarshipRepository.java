package egov.scholarship.escholar.scholarship.repository;

import egov.scholarship.escholar.scholarship.model.SavedScholarship;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Set;

/** Repository for managing scholarships bookmarked by students. */
public interface SavedScholarshipRepository extends JpaRepository<SavedScholarship, Long> {

    /** Loads a student's saved scholarships with their scholarship and provider details. */
    @Query("""
            select ss from SavedScholarship ss
            join fetch ss.scholarship s
            join fetch s.provider p
            join fetch p.user u
            where ss.student.id = :studentId
            order by ss.createdAt desc
            """)
    List<SavedScholarship> findByStudentIdWithScholarshipOrderByCreatedAtDesc(@Param("studentId") Long studentId);

    /** Returns the IDs of scholarships bookmarked by the given student. */
    @Query("select ss.scholarship.id from SavedScholarship ss where ss.student.id = :studentId")
    Set<Long> findSavedScholarshipIdsByStudentId(@Param("studentId") Long studentId);

    boolean existsByStudentIdAndScholarshipId(Long studentId, Long scholarshipId);

    void deleteByStudentIdAndScholarshipId(Long studentId, Long scholarshipId);
}
