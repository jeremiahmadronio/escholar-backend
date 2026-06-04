package egov.scholarship.escholar.auth.repository;

import egov.scholarship.escholar.auth.model.UserOauthAccount;
import egov.scholarship.escholar.shared.enums.OauthProvider;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** Repository for looking up linked external OAuth accounts. */
@Repository
public interface UserOauthAccountRepository extends JpaRepository<UserOauthAccount, Long> {
    Optional<UserOauthAccount> findByProviderAndProviderUserId(OauthProvider provider, String providerUserId);
    boolean existsByUserId(Long userId);
}
