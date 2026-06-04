package egov.scholarship.escholar.auth.repository;

import egov.scholarship.escholar.auth.model.UserCredential;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Repository for managing local password credentials. */
@Repository
public interface UserCredentialRepository extends JpaRepository<UserCredential, Long> {
}
