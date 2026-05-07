package egov.scholarship.escholar.auth.seeder;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserCredential;
import egov.scholarship.escholar.auth.repository.UserCredentialRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminAccountSeeder implements ApplicationRunner {

    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.seed.admin.enabled:true}")
    private boolean seedEnabled;

    @Value("${app.seed.admin.username:rootadmin}")
    private String adminUsername;

    @Value("${app.seed.admin.email:}")
    private String adminEmail;

    @Value("${app.seed.admin.password:}")
    private String adminPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!seedEnabled) {
            return;
        }

        if (adminEmail.isBlank() || adminPassword.isBlank()) {
            log.warn("Root admin seeding skipped: ROOT_ADMIN_EMAIL or ROOT_ADMIN_PASSWORD is not set.");
            return;
        }

        String normalizedEmail = adminEmail.trim().toLowerCase();
        String normalizedUsername = adminUsername.trim();

        if (userRepository.existsByRole(Role.ADMIN)
                || userRepository.existsByEmailIgnoreCase(normalizedEmail)
                || userRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            log.info("System admin account already exists, skipping root admin seed.");
            return;
        }

        User admin = new User();
        admin.setUsername(normalizedUsername);
        admin.setEmail(normalizedEmail);
        admin.setRole(Role.ADMIN);
        admin.setStatus(Status.ACTIVE);
        admin.setEmailVerified(true);
        admin.setDeleteStage(DeleteStage.NONE);

        User savedAdmin = userRepository.save(admin);

        UserCredential credential = UserCredential.builder()
                .user(savedAdmin)
                .passwordHash(passwordEncoder.encode(adminPassword))
                .mustChangePassword(false)
                .failedLoginAttempts(0)
                .build();

        userCredentialRepository.save(credential);
        log.info("Root admin account seeded successfully ({}).", normalizedEmail);
    }
}
