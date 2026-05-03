package egov.scholarship.escholar.auth.repository;

import egov.scholarship.escholar.auth.model.UserOauthAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserOauthAccountRepository extends JpaRepository<UserOauthAccount, Long> {
}
