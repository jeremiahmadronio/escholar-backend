package egov.scholarship.escholar.scholarship.repository;

import egov.scholarship.escholar.scholarship.model.SavedScholarship;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Set;

public interface SavedScholarshipRepository extends JpaRepository<SavedScholarship, Long> {

    @Query("""
            select ss from SavedScholarship ss
            join fetch ss.scholarship s
            join fetch s.provider p
            join fetch p.user u
            where ss.student.id = :studentId
            order by ss.createdAt desc
            """)
    List<SavedScholarship> findByStudentIdWithScholarshipOrderByCreatedAtDesc(@Param("studentId") Long studentId);

    @Query("select ss.scholarship.id from SavedScholarship ss where ss.student.id = :studentId")
    Set<Long> findSavedScholarshipIdsByStudentId(@Param("studentId") Long studentId);

    boolean existsByStudentIdAndScholarshipId(Long studentId, Long scholarshipId);

    void deleteByStudentIdAndScholarshipId(Long studentId, Long scholarshipId);
}
