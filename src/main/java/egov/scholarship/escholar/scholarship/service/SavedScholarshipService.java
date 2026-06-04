package egov.scholarship.escholar.scholarship.service;

import egov.scholarship.escholar.application.repository.ApplicationRepository;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.scholarship.dto.StudentScholarshipSummaryResponse;
import egov.scholarship.escholar.scholarship.model.SavedScholarship;
import egov.scholarship.escholar.scholarship.model.Scholarship;
import egov.scholarship.escholar.scholarship.repository.SavedScholarshipRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import egov.scholarship.escholar.student.model.StudentProfile;
import egov.scholarship.escholar.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Manages student saved / bookmarked scholarships.
 */
@Service
@RequiredArgsConstructor
public class SavedScholarshipService {

    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final ScholarshipRepository scholarshipRepository;
    private final SavedScholarshipRepository savedScholarshipRepository;
    private final ApplicationRepository applicationRepository;
    private final ScholarshipEligibilityScoringService scoringService;

    /** Returns active published scholarships bookmarked by the student. */
    @Transactional(readOnly = true)
    public List<StudentScholarshipSummaryResponse> listSavedScholarships(String studentEmail) {
        User studentUser = findStudentUser(studentEmail);
        StudentProfile student = studentProfileRepository.findById(studentUser.getId())
                .orElse(null);

        List<Scholarship> savedScholarships = savedScholarshipRepository
                .findByStudentIdWithScholarshipOrderByCreatedAtDesc(studentUser.getId())
                .stream()
                .map(SavedScholarship::getScholarship)
                .filter(this::isActivePublished)
                .toList();

        if (savedScholarships.isEmpty()) {
            return List.of();
        }

        Set<Long> savedIds = savedScholarships.stream()
                .map(Scholarship::getId)
                .collect(Collectors.toSet());
        Set<Long> appliedIds = applicationRepository.findAppliedScholarshipIdsByStudentId(studentUser.getId());
        return scoringService.buildSummaries(savedScholarships, student, savedIds, appliedIds);
    }

    /** Adds a scholarship to the student's bookmarks if not already saved. */
    @Transactional
    public void saveScholarship(Long scholarshipId, String studentEmail) {
        User studentUser = findStudentUser(studentEmail);
        Scholarship scholarship = scholarshipRepository.findById(scholarshipId)
                .filter(this::isActivePublished)
                .orElseThrow(() -> new ResourceNotFoundException("Scholarship program not found."));
        if (!savedScholarshipRepository.existsByStudentIdAndScholarshipId(studentUser.getId(), scholarship.getId())) {
            savedScholarshipRepository.save(new SavedScholarship(studentUser, scholarship));
        }
    }

    /** Removes a scholarship from the student's bookmarks. */
    @Transactional
    public void unsaveScholarship(Long scholarshipId, String studentEmail) {
        User studentUser = findStudentUser(studentEmail);
        savedScholarshipRepository.deleteByStudentIdAndScholarshipId(studentUser.getId(), scholarshipId);
    }

    private User findStudentUser(String studentEmail) {
        return userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));
    }

    private boolean isActivePublished(Scholarship item) {
        return item.getDeletedAt() == null
                && "PUBLISHED".equalsIgnoreCase(item.getStatus())
                && item.getProvider().getUser().getDeleteStage() == DeleteStage.NONE
                && item.getProvider().getUser().getDeletedAt() == null
                && item.getProvider().getUser().getStatus() != Status.ARCHIVE;
    }
}
