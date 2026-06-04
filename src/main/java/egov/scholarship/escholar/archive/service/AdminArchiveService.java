package egov.scholarship.escholar.archive.service;

import egov.scholarship.escholar.archive.dto.ArchiveAccountSummaryResponse;
import egov.scholarship.escholar.archive.dto.ArchiveStatsResponse;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Handles admin queries for archived and recently-deleted provider and student accounts.
 */
@Service
@RequiredArgsConstructor
public class AdminArchiveService {

    private final UserRepository userRepository;

    /** Returns summary counts of archived and recently deleted accounts. */
    @Transactional(readOnly = true)
    public ArchiveStatsResponse getStats() {
        LocalDateTime startOfMonth = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        return userRepository.getArchiveStats(
                Role.PROVIDER,
                Role.STUDENT,
                DeleteStage.NONE,
                DeleteStage.SOFT_DELETE,
                DeleteStage.HARD_DELETE,
                Status.ARCHIVE,
                startOfMonth
        );
    }

    /** Returns a paginated list of archived or soft-deleted accounts matching the filters. */
    @Transactional(readOnly = true)
    public Page<ArchiveAccountSummaryResponse> listArchiveTable(
            String state,
            String search,
            Pageable pageable
    ) {
        String stateFilter = "ALL";
        if (state != null && !state.isBlank() && !"ALL".equalsIgnoreCase(state.trim())) {
            String normalized = state.trim().toUpperCase().replace('-', '_');
            if (!"ARCHIVED".equals(normalized) && !"RECENTLY_DELETED".equals(normalized)) {
                throw new BadRequestException("Invalid archive state filter: " + state);
            }
            stateFilter = normalized;
        }

        boolean filterBySearch = search != null && !search.isBlank();
        String searchPattern = filterBySearch
                ? "%" + search.trim().toLowerCase() + "%"
                : "";

        return userRepository.findArchiveTablePage(
                Role.PROVIDER,
                Role.STUDENT,
                DeleteStage.NONE,
                DeleteStage.SOFT_DELETE,
                Status.ARCHIVE,
                stateFilter,
                filterBySearch,
                searchPattern,
                pageable
        );
    }
}
