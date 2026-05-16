package egov.scholarship.escholar.archive.scheduler;

import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Status;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Automatically promotes soft-deleted accounts to permanent deletion after 30 days.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ArchivePurgeScheduler {

    private static final long RETENTION_DAYS = 30L;

    private final UserRepository userRepository;

    @Transactional
    @Scheduled(cron = "0 0 0 * * *")
    public void purgeExpiredRecentlyDeletedAccounts() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime cutoff = now.minusDays(RETENTION_DAYS);

        int purgedCount = userRepository.purgeExpiredSoftDeletedUsers(
                DeleteStage.SOFT_DELETE,
                DeleteStage.HARD_DELETE,
                Status.INACTIVE,
                cutoff,
                now
        );

        if (purgedCount > 0) {
            log.info("Permanently deleted {} expired recently-deleted account(s) older than {} days.", purgedCount, RETENTION_DAYS);
        }
    }
}
