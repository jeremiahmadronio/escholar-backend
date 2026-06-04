package egov.scholarship.escholar.scholarship.service;

import egov.scholarship.escholar.application.repository.ApplicationRepository;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.provider.model.ProviderProfile;
import egov.scholarship.escholar.provider.repository.ProviderProfileRepository;
import egov.scholarship.escholar.scholarship.dto.ProviderScholarshipKpiResponse;
import egov.scholarship.escholar.scholarship.dto.ProviderScholarshipSummaryResponse;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse.EssayPromptResponse;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse.RequirementResponse;
import egov.scholarship.escholar.scholarship.model.Scholarship;
import egov.scholarship.escholar.scholarship.model.ScholarshipPrioritySector;
import egov.scholarship.escholar.scholarship.model.ScholarshipTargetCourse;
import egov.scholarship.escholar.scholarship.repository.ScholarshipEssayPromptRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipPrioritySectorRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipRequirementRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipTargetCourseRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Handles read-only queries and KPI aggregations for provider scholarship programs.
 */
@Service
@RequiredArgsConstructor
public class ProviderScholarshipQueryService {

    private final UserRepository userRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ScholarshipRepository scholarshipRepository;
    private final ScholarshipTargetCourseRepository targetCourseRepository;
    private final ScholarshipPrioritySectorRepository prioritySectorRepository;
    private final ScholarshipRequirementRepository requirementRepository;
    private final ScholarshipEssayPromptRepository essayPromptRepository;
    private final ApplicationRepository applicationRepository;
    private final ScholarshipChildrenSyncService childrenSyncService;

    /** Computes program status counts, slot totals, and applicant metrics for the provider. */
    @Transactional(readOnly = true)
    public ProviderScholarshipKpiResponse getKpis(Authentication authentication) {
        ProviderProfile provider = resolveProvider(authentication);
        List<Scholarship> scholarships = scholarshipRepository
                .findByProviderUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(provider.getUserId())
                .stream()
                .filter(s -> !"ARCHIVED".equalsIgnoreCase(s.getStatus()))
                .toList();

        long published = 0;
        long draft = 0;
        long paused = 0;
        long closed = 0;
        long totalSlots = 0;

        for (Scholarship s : scholarships) {
            String st = s.getStatus() != null ? s.getStatus().toUpperCase() : "DRAFT";
            if ("ARCHIVED".equals(st)) {
                continue;
            }
            switch (st) {
                case "PUBLISHED" -> published++;
                case "PAUSED" -> paused++;
                case "CLOSED" -> closed++;
                default -> draft++;
            }
            if (!"DRAFT".equals(st) && s.getSlotsAvailable() != null) {
                totalSlots += s.getSlotsAvailable();
            }
        }

        Map<Long, long[]> metrics = loadApplicationMetrics(provider.getUserId());
        long totalApplicants = 0;
        long filledSlots = 0;
        for (long[] counts : metrics.values()) {
            totalApplicants += counts[0];
            filledSlots += counts[1];
        }

        double utilization = totalSlots > 0
                ? Math.round((filledSlots * 1000.0) / totalSlots) / 10.0
                : 0.0;

        return new ProviderScholarshipKpiResponse(
                published,
                draft,
                paused,
                closed,
                totalSlots,
                totalApplicants,
                filledSlots,
                utilization
        );
    }

    /** Lists non-archived scholarship programs owned by the signed-in provider. */
    @Transactional(readOnly = true)
    public List<ProviderScholarshipSummaryResponse> listScholarships(Authentication authentication) {
        ProviderProfile provider = resolveProvider(authentication);
        return listScholarshipsByProviderId(provider.getUserId());
    }

    /** Lists non-archived scholarship programs for a given provider user ID. */
    @Transactional(readOnly = true)
    public List<ProviderScholarshipSummaryResponse> listScholarshipsByProviderId(Long providerId) {
        List<Scholarship> scholarships = scholarshipRepository
                .findByProviderUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(providerId)
                .stream()
                .filter(s -> !"ARCHIVED".equalsIgnoreCase(s.getStatus()))
                .toList();

        if (scholarships.isEmpty()) {
            return List.of();
        }

        List<Long> ids = scholarships.stream().map(Scholarship::getId).toList();
        Map<Long, List<String>> coursesByScholarship = new HashMap<>();
        for (ScholarshipTargetCourse tc : targetCourseRepository.findByScholarshipIdIn(ids)) {
            coursesByScholarship
                    .computeIfAbsent(tc.getScholarship().getId(), k -> new ArrayList<>())
                    .add(tc.getCourseGroup());
        }

        Map<Long, long[]> metrics = loadApplicationMetrics(providerId);

        return scholarships.stream()
                .map(s -> {
                    long[] counts = metrics.getOrDefault(s.getId(), new long[]{0L, 0L});
                    return new ProviderScholarshipSummaryResponse(
                            s.getId(),
                            s.getTitle(),
                            s.getStatus(),
                            s.getSlotsAvailable(),
                            counts[1],
                            counts[0],
                            s.getApplicationStart(),
                            s.getApplicationEnd(),
                            s.getYearLevel(),
                            coursesByScholarship.getOrDefault(s.getId(), List.of()),
                            s.getCreatedAt()
                    );
                })
                .toList();
    }

    /** Returns full details of a scholarship program owned by the signed-in provider. */
    @Transactional(readOnly = true)
    public ScholarshipResponse getScholarship(Long id, Authentication authentication) {
        ProviderProfile provider = resolveProvider(authentication);
        return getScholarshipByProviderId(id, provider.getUserId());
    }

    /** Returns full details of a scholarship program for the given provider user ID. */
    @Transactional(readOnly = true)
    public ScholarshipResponse getScholarshipByProviderId(Long id, Long providerId) {
        Scholarship s = scholarshipRepository
                .findByIdAndProviderUserIdAndDeletedAtIsNull(id, providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Scholarship program not found."));

        List<String> courses = targetCourseRepository.findByScholarshipId(s.getId())
                .stream()
                .map(ScholarshipTargetCourse::getCourseGroup)
                .toList();
        List<String> sectors = prioritySectorRepository.findByScholarshipId(s.getId())
                .stream()
                .map(ScholarshipPrioritySector::getSector)
                .toList();
        List<RequirementResponse> reqs = requirementRepository.findByScholarshipIdOrderBySortOrderAsc(s.getId())
                .stream()
                .map(childrenSyncService::toRequirementResponse)
                .toList();
        List<EssayPromptResponse> prompts = essayPromptRepository.findByScholarshipIdOrderBySortOrderAsc(s.getId())
                .stream()
                .map(childrenSyncService::toEssayPromptResponse)
                .toList();

        return childrenSyncService.toResponse(s, courses, sectors, reqs, prompts);
    }

    /** Loads total applicant and approved scholar counts grouped by scholarship ID. */
    public Map<Long, long[]> loadApplicationMetrics(Long providerId) {
        Map<Long, long[]> map = new HashMap<>();
        for (Object[] row : applicationRepository.countApplicationMetricsByProvider(providerId)) {
            Long scholarshipId = ((Number) row[0]).longValue();
            long applicantCount = row[1] != null ? ((Number) row[1]).longValue() : 0L;
            long approvedCount = row[2] != null ? ((Number) row[2]).longValue() : 0L;
            map.put(scholarshipId, new long[]{applicantCount, approvedCount});
        }
        return map;
    }

    private ProviderProfile resolveProvider(Authentication authentication) {
        User actor = userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(authentication.getName(), DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider user not found."));
        return providerProfileRepository.findById(actor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Provider profile not found."));
    }
}
