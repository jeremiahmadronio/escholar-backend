package egov.scholarship.escholar.student.service;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.repository.UserOauthAccountRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import egov.scholarship.escholar.student.dto.StudentDetailResponse;
import egov.scholarship.escholar.student.dto.StudentSummaryResponse;
import egov.scholarship.escholar.student.model.StudentProfile;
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
    private final UserOauthAccountRepository userOauthAccountRepository;

    /** Returns detailed profile and account info for a single student. */
    @Transactional(readOnly = true)
    public StudentDetailResponse getStudentById(Long studentId) {
        StudentProfile profile = studentProfileRepository
                .findByUserIdWithUser(studentId, Role.STUDENT, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found"));

        User user = profile.getUser();
        String loginMethod = userOauthAccountRepository.existsByUserId(studentId)
                ? "GOOGLE"
                : "MANUAL";

        return new StudentDetailResponse(
                profile.getUserId(),
                user.getEmail(),
                profile.getFirstName(),
                profile.getMiddleName(),
                profile.getLastName(),
                buildFullName(profile.getFirstName(), profile.getMiddleName(), profile.getLastName()),
                profile.getBirthdate(),
                profile.getContactNo(),
                profile.getStreet(),
                profile.getBarangay(),
                profile.getCity(),
                profile.getProvince(),
                profile.getZipCode(),
                profile.getSchool(),
                profile.getCourse(),
                profile.getYearLevel(),
                profile.getGpa(),
                profile.getPhotoUrl(),
                loginMethod,
                user.getStatus().name(),
                user.getCreatedAt(),
                user.getLastLoginAt()
        );
    }

    private String buildFullName(String firstName, String middleName, String lastName) {
        StringBuilder sb = new StringBuilder();
        if (firstName != null && !firstName.isBlank()) {
            sb.append(firstName.trim());
        }
        if (middleName != null && !middleName.isBlank()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(middleName.trim());
        }
        if (lastName != null && !lastName.isBlank()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(lastName.trim());
        }
        return sb.toString();
    }

    /** Returns a paginated list of non-archived students with login-method and search filters. */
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
