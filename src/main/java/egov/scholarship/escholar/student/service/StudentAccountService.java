package egov.scholarship.escholar.student.service;

import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.student.dto.StudentSummaryResponse;
import egov.scholarship.escholar.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles admin queries for the student accounts directory table.
 */
@Service
@RequiredArgsConstructor
public class StudentAccountService {

    private final StudentProfileRepository studentProfileRepository;

    @Transactional(readOnly = true)
    public Page<StudentSummaryResponse> listStudentTable(
            String search,
            String loginMethod,
            Pageable pageable
    ) {
        boolean filterBySearch = search != null && !search.isBlank();
        String searchPattern = filterBySearch
                ? "%" + search.trim().toLowerCase() + "%"
                : "";

        String loginMethodFilter = "ALL";
        if (loginMethod != null && !loginMethod.isBlank() && !"ALL".equalsIgnoreCase(loginMethod.trim())) {
            String normalized = loginMethod.trim().toUpperCase();
            if (!"MANUAL".equals(normalized) && !"GOOGLE".equals(normalized)) {
                throw new BadRequestException("Invalid loginMethod filter: " + loginMethod);
            }
            loginMethodFilter = normalized;
        }

        return studentProfileRepository.findStudentTablePage(
                Role.STUDENT,
                DeleteStage.NONE,
                Status.ARCHIVE,
                loginMethodFilter,
                filterBySearch,
                searchPattern,
                pageable
        );
    }
}
