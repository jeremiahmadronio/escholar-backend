package egov.scholarship.escholar.auth.repository;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndDeleteStageNot(String email, DeleteStage deleteStage);
    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByRole(Role role);
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByEmailIgnoreCaseAndDeleteStageNot(String email, DeleteStage deleteStage);
}
