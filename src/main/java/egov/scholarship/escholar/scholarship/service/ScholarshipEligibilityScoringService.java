package egov.scholarship.escholar.scholarship.service;

import egov.scholarship.escholar.application.repository.ApplicationRepository;
import egov.scholarship.escholar.scholarship.dto.StudentScholarshipSummaryResponse;
import egov.scholarship.escholar.scholarship.model.Scholarship;
import egov.scholarship.escholar.scholarship.model.ScholarshipPrioritySector;
import egov.scholarship.escholar.scholarship.model.ScholarshipTargetCourse;
import egov.scholarship.escholar.scholarship.repository.ScholarshipPrioritySectorRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipTargetCourseRepository;
import egov.scholarship.escholar.student.model.StudentProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Evaluates student scholarship eligibility and computes SAW (Simple Additive Weighting)
 * match scores across GWA, target course, year level, and slot availability criteria.
 */
@Service
@RequiredArgsConstructor
public class ScholarshipEligibilityScoringService {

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

    private final ScholarshipTargetCourseRepository targetCourseRepository;
    private final ScholarshipPrioritySectorRepository prioritySectorRepository;
    private final ApplicationRepository applicationRepository;

    /** Returns reasons why a student is not eligible to apply for the given scholarship. */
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

    /** Builds scored scholarship summaries for a list of scholarships and a student profile. */
    public List<StudentScholarshipSummaryResponse> buildSummaries(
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

    /** Checks eligibility rules and calculates the SAW match score for one scholarship. */
    public StudentScholarshipSummaryResponse evaluateAndScore(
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

        if (s.getApplicationEnd() != null && today.isAfter(s.getApplicationEnd())) {
            ineligibleReasons.add("Application deadline has passed");
        }
        if (s.getSlotsAvailable() != null && s.getSlotsAvailable() > 0 && slotsLeft <= 0) {
            ineligibleReasons.add("No remaining slots available");
        }

        double gwaScore = evaluateGwa(s, student, matchReasons, ineligibleReasons);
        double courseScore = evaluateCourse(targetCourses, student, matchReasons, ineligibleReasons);
        double yearLevelScore = evaluateYearLevel(s.getYearLevel(), student, matchReasons, ineligibleReasons);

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
