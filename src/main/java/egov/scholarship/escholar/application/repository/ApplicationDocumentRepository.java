package egov.scholarship.escholar.application.repository;

import egov.scholarship.escholar.application.model.ApplicationDocument;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationDocumentRepository extends JpaRepository<ApplicationDocument, Long> {
}
