package egov.scholarship.escholar.scholarship.service;

import egov.scholarship.escholar.application.repository.ApplicationRepository;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse.EssayPromptResponse;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse.RequirementResponse;
import egov.scholarship.escholar.scholarship.dto.StudentScholarshipDetailResponse;
import egov.scholarship.escholar.scholarship.dto.StudentScholarshipSummaryResponse;
import egov.scholarship.escholar.scholarship.model.SavedScholarship;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class StudentScholarshipService {

    private static final double WEIGHT_GWA = 0.35;
    private static final double WEIGHT_COURSE = 0.30;
    private static final double WEIGHT_YEAR_LEVEL = 0.20;
    private static final double WEIGHT_SLOTS = 0.15;

    private static final Map<String, List<String>> COURSE_GROUP_KEYWORDS = Map.of(
            "STEM / Computer Science & IT", List.of("stem", "computer", "it", "information technology", "software", "data science", "math", "science", "biology", "chemistry", "physics", "statistics"),
            "Engineering & Tech", List.of("engineering", "tech", "architecture", "civil", "mechanical", "electrical", "electronics", "industrial"),
            "Business & Accountancy", List.of("business", "accountancy", "accounting", "finance", "management", "marketing", "economics", "entrepreneurship"),
            "Teacher Education", List.of("education", "teaching", "pedagogy", "beed", "bsed"),
            "Health Sciences / Nursing", List.of("nursing", "health", "medical", "medicine", "pharmacy", "medtech", "physical therapy", "public health"),
            "Arts & Humanities", List.of("arts", "humanities", "literature", "communication", "journalism", "fine arts", "design"),
            "Social Sciences", List.of("social", "psychology", "sociology", "political", "public administration", "criminology")
    );

    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final ScholarshipRepository scholarshipRepository;
    private final ScholarshipTargetCourseRepository targetCourseRepository;
    private final ScholarshipPrioritySectorRepository prioritySectorRepository;
    private final ScholarshipRequirementRepository requirementRepository;
    private final ScholarshipEssayPromptRepository essayPromptRepository;
    private final ApplicationRepository applicationRepository;
    private final SavedScholarshipRepository savedScholarshipRepository;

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
        List<StudentScholarshipSummaryResponse> results = buildSummaries(published, student, savedIds, appliedIds);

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
                .collect(java.util.stream.Collectors.toSet());
        Set<Long> appliedIds = applicationRepository.findAppliedScholarshipIdsByStudentId(studentUser.getId());
        return buildSummaries(savedScholarships, student, savedIds, appliedIds);
    }

    @Transactional
    public void saveScholarship(Long scholarshipId, String studentEmail) {
        User studentUser = findStudentUser(studentEmail);
        Scholarship scholarship = findActivePublishedScholarship(scholarshipId);
        if (!savedScholarshipRepository.existsByStudentIdAndScholarshipId(studentUser.getId(), scholarship.getId())) {
            savedScholarshipRepository.save(new SavedScholarship(studentUser, scholarship));
        }
    }

    @Transactional
    public void unsaveScholarship(Long scholarshipId, String studentEmail) {
        User studentUser = findStudentUser(studentEmail);
        savedScholarshipRepository.deleteByStudentIdAndScholarshipId(studentUser.getId(), scholarshipId);
    }

    @Transactional(readOnly = true)
    public StudentScholarshipDetailResponse getScholarshipDetails(Long id, String studentEmail) {
        User studentUser = findStudentUser(studentEmail);
        StudentProfile student = studentProfileRepository.findById(studentUser.getId())
                .orElse(null);

        Scholarship s = findActivePublishedScholarship(id);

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
        StudentScholarshipSummaryResponse evaluated = evaluateAndScore(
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

    public List<String> getIneligibilityReasonsForApplication(Scholarship s, StudentProfile student) {
        List<String> targetCourses = targetCourseRepository.findByScholarshipId(s.getId())
                .stream()
                .map(ScholarshipTargetCourse::getCourseGroup)
                .toList();
        long approved = 0L;
        for (Object[] row : applicationRepository.countApprovedSlotsByScholarshipIds(List.of(s.getId()))) {
            approved = row[1] != null ? ((Number) row[1]).longValue() : 0L;
        }
        long slotsAvailable = s.getSlotsAvailable() != null ? s.getSlotsAvailable() : 0L;
        long slotsLeft = slotsAvailable > 0 ? Math.max(0L, slotsAvailable - approved) : 0L;

        return evaluateAndScore(
                s,
                student,
                targetCourses,
                List.of(),
                slotsLeft,
                LocalDate.now(),
                false,
                false
        ).ineligibleReasons();
    }

    private User findStudentUser(String studentEmail) {
        return userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));
    }

    private Scholarship findActivePublishedScholarship(Long id) {
        return scholarshipRepository.findById(id)
                .filter(this::isActivePublished)
                .orElseThrow(() -> new ResourceNotFoundException("Scholarship program not found."));
    }

    private boolean isActivePublished(Scholarship item) {
        return item.getDeletedAt() == null
                && "PUBLISHED".equalsIgnoreCase(item.getStatus())
                && item.getProvider().getUser().getDeleteStage() == DeleteStage.NONE
                && item.getProvider().getUser().getDeletedAt() == null
                && item.getProvider().getUser().getStatus() != Status.ARCHIVE;
    }

    private List<StudentScholarshipSummaryResponse> buildSummaries(
            List<Scholarship> scholarships,
            StudentProfile student,
            Set<Long> savedIds,
            Set<Long> appliedIds
    ) {
        List<Long> ids = scholarships.stream().map(Scholarship::getId).toList();
        Map<Long, List<String>> coursesByScholarship = new HashMap<>();
        for (ScholarshipTargetCourse tc : targetCourseRepository.findByScholarshipIdIn(ids)) {
            coursesByScholarship
                    .computeIfAbsent(tc.getScholarship().getId(), k -> new ArrayList<>())
                    .add(tc.getCourseGroup());
        }

        Map<Long, List<String>> sectorsByScholarship = new HashMap<>();
        for (ScholarshipPrioritySector ps : prioritySectorRepository.findAll()) {
            if (ids.contains(ps.getScholarship().getId())) {
                sectorsByScholarship
                        .computeIfAbsent(ps.getScholarship().getId(), k -> new ArrayList<>())
                        .add(ps.getSector());
            }
        }

        Map<Long, Long> approvedByScholarship = new HashMap<>();
        for (Object[] row : applicationRepository.countApprovedSlotsByScholarshipIds(ids)) {
            Long scholarshipId = ((Number) row[0]).longValue();
            long approvedCount = row[1] != null ? ((Number) row[1]).longValue() : 0L;
            approvedByScholarship.put(scholarshipId, approvedCount);
        }

        LocalDate today = LocalDate.now();
        List<StudentScholarshipSummaryResponse> results = new ArrayList<>(scholarships.size());
        for (Scholarship s : scholarships) {
            List<String> targetCourses = coursesByScholarship.getOrDefault(s.getId(), List.of());
            List<String> prioritySectors = sectorsByScholarship.getOrDefault(s.getId(), List.of());
            long approved = approvedByScholarship.getOrDefault(s.getId(), 0L);
            long slotsAvailable = s.getSlotsAvailable() != null ? s.getSlotsAvailable() : 0L;
            long slotsLeft = slotsAvailable > 0 ? Math.max(0L, slotsAvailable - approved) : 0L;

            results.add(evaluateAndScore(
                    s,
                    student,
                    targetCourses,
                    prioritySectors,
                    slotsLeft,
                    today,
                    savedIds.contains(s.getId()),
                    appliedIds.contains(s.getId())
            ));
        }
        return results;
    }

    private StudentScholarshipSummaryResponse evaluateAndScore(
            Scholarship s,
            StudentProfile student,
            List<String> targetCourses,
            List<String> prioritySectors,
            long slotsLeft,
            LocalDate today,
            boolean saved,
            boolean applied
    ) {
        List<String> matchReasons = new ArrayList<>();
        List<String> ineligibleReasons = new ArrayList<>();

        // Rule 1: Application window & slots
        if (s.getApplicationEnd() != null && today.isAfter(s.getApplicationEnd())) {
            ineligibleReasons.add("Application deadline has passed");
        }
        if (s.getSlotsAvailable() != null && s.getSlotsAvailable() > 0 && slotsLeft <= 0) {
            ineligibleReasons.add("No remaining slots available");
        }

        // Rule 2 & SAW Criterion 1: GWA fit
        double gwaScore = evaluateGwa(s, student, matchReasons, ineligibleReasons);

        // Rule 3 & SAW Criterion 2: Target course alignment
        double courseScore = evaluateCourse(targetCourses, student, matchReasons, ineligibleReasons);

        // Rule 4 & SAW Criterion 3: Year level alignment
        double yearLevelScore = evaluateYearLevel(s.getYearLevel(), student, matchReasons, ineligibleReasons);

        // SAW Criterion 4: Slot availability ratio
        double slotScore = 0.5;
        if (s.getSlotsAvailable() != null && s.getSlotsAvailable() > 0) {
            slotScore = Math.min(1.0, Math.max(0.0, (double) slotsLeft / s.getSlotsAvailable()));
        }

        double rawSaw = (WEIGHT_GWA * gwaScore)
                + (WEIGHT_COURSE * courseScore)
                + (WEIGHT_YEAR_LEVEL * yearLevelScore)
                + (WEIGHT_SLOTS * slotScore);
        int matchScore = (int) Math.round(Math.min(100.0, Math.max(0.0, rawSaw * 100.0)));
        boolean eligible = ineligibleReasons.isEmpty();

        return new StudentScholarshipSummaryResponse(
                s.getId(),
                s.getTitle(),
                s.getDescription(),
                s.getProvider().getOrganizationName(),
                s.getProvider().getOrganizationType() != null
                        ? s.getProvider().getOrganizationType().name()
                        : "",
                s.getTuitionSubsidy(),
                s.getMonthlyAllowance(),
                s.getBookAllowance(),
                s.getEnforceMinGwa(),
                s.getMinGwa(),
                s.getSlotsAvailable(),
                slotsLeft,
                s.getApplicationStart(),
                s.getApplicationEnd(),
                s.getYearLevel(),
                targetCourses,
                prioritySectors,
                eligible,
                matchScore,
                matchReasons,
                ineligibleReasons,
                saved,
                applied
        );
    }

    private double evaluateGwa(
            Scholarship s,
            StudentProfile student,
            List<String> matchReasons,
            List<String> ineligibleReasons
    ) {
        if (!Boolean.TRUE.equals(s.getEnforceMinGwa()) || s.getMinGwa() == null) {
            matchReasons.add("No minimum GWA cutoff");
            return student != null && student.getGpa() != null ? 1.0 : 0.8;
        }

        BigDecimal studentGpa = student != null ? student.getGpa() : null;
        if (studentGpa == null) {
            ineligibleReasons.add("Set your GWA in your profile to verify eligibility");
            return 0.3;
        }

        double stu = studentGpa.doubleValue();
        double cutoff = s.getMinGwa().doubleValue();
        if (stu <= cutoff) {
            matchReasons.add("Meets GWA requirement (" + s.getMinGwa() + ")");
            double denom = Math.max(0.01, cutoff - 1.0);
            double headroom = Math.min(1.0, Math.max(0.0, (cutoff - stu) / denom));
            return 0.75 + (0.25 * headroom);
        }

        ineligibleReasons.add("Requires GWA " + s.getMinGwa() + " or better");
        return Math.max(0.0, 0.5 - 0.25 * (stu - cutoff));
    }

    private double evaluateCourse(
            List<String> targetCourses,
            StudentProfile student,
            List<String> matchReasons,
            List<String> ineligibleReasons
    ) {
        if (targetCourses.isEmpty() || targetCourses.contains("All Accredited Programs")) {
            matchReasons.add("Open to all accredited courses");
            return 1.0;
        }

        String studentCourse = student != null && student.getCourse() != null
                ? student.getCourse().trim().toLowerCase(Locale.ROOT)
                : "";
        if (studentCourse.isEmpty()) {
            ineligibleReasons.add("Course not set in student profile");
            return 0.2;
        }

        for (String group : targetCourses) {
            if (studentCourse.equalsIgnoreCase(group)) {
                matchReasons.add("Matches your course (" + group + ")");
                return 1.0;
            }
            List<String> keywords = COURSE_GROUP_KEYWORDS.getOrDefault(group, List.of());
            for (String kw : keywords) {
                if (studentCourse.contains(kw)) {
                    matchReasons.add("Matches target course (" + group + ")");
                    return 1.0;
                }
            }
        }

        ineligibleReasons.add("Restricted to " + String.join(", ", targetCourses));
        return 0.1;
    }

    private double evaluateYearLevel(
            String requiredYearLevel,
            StudentProfile student,
            List<String> matchReasons,
            List<String> ineligibleReasons
    ) {
        if (requiredYearLevel == null || requiredYearLevel.isBlank() || "ANY".equalsIgnoreCase(requiredYearLevel)) {
            matchReasons.add("Open to all year levels");
            return 1.0;
        }

        String studentYear = student != null && student.getYearLevel() != null
                ? student.getYearLevel().trim()
                : "";
        if (studentYear.isEmpty()) {
            ineligibleReasons.add("Year level not set in student profile");
            return 0.2;
        }

        if (studentYear.equalsIgnoreCase(requiredYearLevel.trim())) {
            matchReasons.add("Matches your year level (" + requiredYearLevel + ")");
            return 1.0;
        }

        ineligibleReasons.add("Requires " + requiredYearLevel);
        return 0.1;
    }
}
