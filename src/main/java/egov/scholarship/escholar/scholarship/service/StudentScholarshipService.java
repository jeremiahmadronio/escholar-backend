package egov.scholarship.escholar.scholarship.service;

import egov.scholarship.escholar.application.repository.ApplicationRepository;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse.EssayPromptResponse;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse.RequirementResponse;
import egov.scholarship.escholar.scholarship.dto.StudentScholarshipDetailResponse;
import egov.scholarship.escholar.scholarship.dto.StudentScholarshipSummaryResponse;
import egov.scholarship.escholar.scholarship.model.Scholarship;
import egov.scholarship.escholar.scholarship.model.ScholarshipPrioritySector;
import egov.scholarship.escholar.scholarship.model.ScholarshipTargetCourse;
import egov.scholarship.escholar.scholarship.repository.SavedScholarshipRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipEssayPromptRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipPrioritySectorRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipRequirementRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipTargetCourseRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import egov.scholarship.escholar.student.model.StudentProfile;
import egov.scholarship.escholar.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Coordinates student scholarship discovery and details while delegating eligibility scoring
 * to {@link ScholarshipEligibilityScoringService} and bookmarks to {@link SavedScholarshipService}.
 */
@Service
@RequiredArgsConstructor
public class StudentScholarshipService {

    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final ScholarshipRepository scholarshipRepository;
    private final ScholarshipTargetCourseRepository targetCourseRepository;
    private final ScholarshipPrioritySectorRepository prioritySectorRepository;
    private final ScholarshipRequirementRepository requirementRepository;
    private final ScholarshipEssayPromptRepository essayPromptRepository;
    private final ApplicationRepository applicationRepository;
    private final SavedScholarshipRepository savedScholarshipRepository;
    private final ScholarshipEligibilityScoringService scoringService;
    private final SavedScholarshipService savedScholarshipService;

    /** Returns active published scholarships sorted by eligibility, match score, and deadline. */
    @Transactional(readOnly = true)
    public List<StudentScholarshipSummaryResponse> browseScholarships(String studentEmail) {
        User studentUser = findStudentUser(studentEmail);
        StudentProfile student = studentProfileRepository.findById(studentUser.getId())
                .orElse(null);

        List<Scholarship> published = scholarshipRepository.findAllActivePublishedScholarships(
                DeleteStage.NONE,
                Status.ARCHIVE
        );
        if (published.isEmpty()) {
            return List.of();
        }

        Set<Long> savedIds = savedScholarshipRepository.findSavedScholarshipIdsByStudentId(studentUser.getId());
        Set<Long> appliedIds = applicationRepository.findAppliedScholarshipIdsByStudentId(studentUser.getId());
        List<StudentScholarshipSummaryResponse> results = scoringService.buildSummaries(
                published,
                student,
                savedIds,
                appliedIds
        );

        results.sort(
                Comparator.comparing(StudentScholarshipSummaryResponse::eligible).reversed()
                        .thenComparing(StudentScholarshipSummaryResponse::matchScore, Comparator.reverseOrder())
                        .thenComparing(
                                StudentScholarshipSummaryResponse::applicationEnd,
                                Comparator.nullsLast(Comparator.naturalOrder())
                        )
        );

        return results;
    }

    /** Lists active published scholarships bookmarked by the student. */
    @Transactional(readOnly = true)
    public List<StudentScholarshipSummaryResponse> listSavedScholarships(String studentEmail) {
        return savedScholarshipService.listSavedScholarships(studentEmail);
    }

    /** Bookmarks a scholarship for the student. */
    @Transactional
    public void saveScholarship(Long scholarshipId, String studentEmail) {
        savedScholarshipService.saveScholarship(scholarshipId, studentEmail);
    }

    /** Removes a scholarship from the student's bookmarks. */
    @Transactional
    public void unsaveScholarship(Long scholarshipId, String studentEmail) {
        savedScholarshipService.unsaveScholarship(scholarshipId, studentEmail);
    }

    /** Returns full details, requirements, essay prompts, and match breakdown for one scholarship. */
    @Transactional(readOnly = true)
    public StudentScholarshipDetailResponse getScholarshipDetails(Long id, String studentEmail) {
        User studentUser = findStudentUser(studentEmail);
        StudentProfile student = studentProfileRepository.findById(studentUser.getId())
                .orElse(null);

        Scholarship s = scholarshipRepository.findById(id)
                .filter(this::isActivePublished)
                .orElseThrow(() -> new ResourceNotFoundException("Scholarship program not found."));

        List<String> targetCourses = targetCourseRepository.findByScholarshipId(s.getId())
                .stream()
                .map(ScholarshipTargetCourse::getCourseGroup)
                .toList();
        List<String> prioritySectors = prioritySectorRepository.findByScholarshipId(s.getId())
                .stream()
                .map(ScholarshipPrioritySector::getSector)
                .toList();
        List<RequirementResponse> requirements = requirementRepository
                .findByScholarshipIdOrderBySortOrderAsc(s.getId())
                .stream()
                .map(r -> new RequirementResponse(
                        r.getId(),
                        r.getDocCode(),
                        r.getLabel(),
                        r.getIsCustom(),
                        r.getSortOrder()
                ))
                .toList();
        List<EssayPromptResponse> essayPrompts = essayPromptRepository
                .findByScholarshipIdOrderBySortOrderAsc(s.getId())
                .stream()
                .map(p -> new EssayPromptResponse(
                        p.getId(),
                        p.getPrompt(),
                        p.getMaxWords(),
                        p.getSortOrder()
                ))
                .toList();

        long approved = 0L;
        for (Object[] row : applicationRepository.countApprovedSlotsByScholarshipIds(List.of(s.getId()))) {
            approved = row[1] != null ? ((Number) row[1]).longValue() : 0L;
        }
        long slotsAvailable = s.getSlotsAvailable() != null ? s.getSlotsAvailable() : 0L;
        long slotsLeft = slotsAvailable > 0 ? Math.max(0L, slotsAvailable - approved) : 0L;

        boolean saved = savedScholarshipRepository.existsByStudentIdAndScholarshipId(
                studentUser.getId(),
                s.getId()
        );
        boolean applied = applicationRepository
                .existsByScholarshipIdAndStudentUserIdAndDeletedAtIsNullAndStatusNot(
                        s.getId(),
                        studentUser.getId(),
                        "CANCELLED"
                );
        StudentScholarshipSummaryResponse evaluated = scoringService.evaluateAndScore(
                s,
                student,
                targetCourses,
                prioritySectors,
                slotsLeft,
                LocalDate.now(),
                saved,
                applied
        );

        return new StudentScholarshipDetailResponse(
                evaluated.id(),
                evaluated.title(),
                evaluated.description(),
                evaluated.providerName(),
                evaluated.organizationType(),
                s.getProvider().getWebsite(),
                evaluated.tuitionSubsidy(),
                evaluated.monthlyAllowance(),
                evaluated.bookAllowance(),
                evaluated.enforceMinGwa(),
                evaluated.minGwa(),
                s.getMaxHouseholdIncome(),
                evaluated.slotsAvailable(),
                evaluated.slotsLeft(),
                evaluated.applicationStart(),
                evaluated.applicationEnd(),
                evaluated.yearLevel(),
                s.getResidencyType(),
                evaluated.targetCourses(),
                evaluated.prioritySectors(),
                requirements,
                essayPrompts,
                evaluated.eligible(),
                evaluated.matchScore(),
                evaluated.matchReasons(),
                evaluated.ineligibleReasons(),
                evaluated.saved(),
                evaluated.applied()
        );
    }

    /** Returns eligibility block reasons before an application is submitted. */
    public List<String> getIneligibilityReasonsForApplication(Scholarship s, StudentProfile student) {
        return scoringService.getIneligibilityReasonsForApplication(s, student);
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
