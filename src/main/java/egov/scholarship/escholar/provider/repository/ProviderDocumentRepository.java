package egov.scholarship.escholar.provider.repository;

import egov.scholarship.escholar.provider.model.ProviderDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProviderDocumentRepository extends JpaRepository<ProviderDocument, Long> {
}
