package egov.scholarship.escholar.admin.repository;

import egov.scholarship.escholar.admin.model.AdminProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Repository for reading and saving admin profile records. */
@Repository
public interface AdminProfileRepository extends JpaRepository<AdminProfile, Long> {
}
