package egov.scholarship.escholar.application.repository;

import egov.scholarship.escholar.application.model.ApplicationMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ApplicationMessageRepository extends JpaRepository<ApplicationMessage, Long> {

    @Query("""
            SELECT m FROM ApplicationMessage m
            JOIN FETCH m.sender s
            WHERE m.application.id = :applicationId
            ORDER BY m.createdAt ASC, m.id ASC
            """)
    List<ApplicationMessage> findByApplicationIdOrderByCreatedAtAsc(@Param("applicationId") Long applicationId);
}
