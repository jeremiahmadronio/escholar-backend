package egov.scholarship.escholar.scholarship.service;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.provider.model.ProviderProfile;
import egov.scholarship.escholar.provider.repository.ProviderProfileRepository;
import egov.scholarship.escholar.scholarship.dto.CreateScholarshipRequest;
import egov.scholarship.escholar.scholarship.dto.ProviderScholarshipKpiResponse;
import egov.scholarship.escholar.scholarship.dto.ProviderScholarshipSummaryResponse;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse.EssayPromptResponse;
import egov.scholarship.escholar.scholarship.dto.ScholarshipResponse.RequirementResponse;
import egov.scholarship.escholar.scholarship.model.Scholarship;
import egov.scholarship.escholar.scholarship.model.ScholarshipEssayPrompt;
import egov.scholarship.escholar.scholarship.model.ScholarshipPrioritySector;
import egov.scholarship.escholar.scholarship.model.ScholarshipTargetCourse;
import egov.scholarship.escholar.scholarship.repository.ScholarshipEssayPromptRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipPrioritySectorRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipRequirementRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipTargetCourseRepository;
import egov.scholarship.escholar.shared.audit.service.AuditLogService;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Coordinates provider scholarship lifecycle mutations (create, update, status change,
 * duplicate, and soft delete) while delegating reads to {@link ProviderScholarshipQueryService}.
 */
@Service
@RequiredArgsConstructor
public class ProviderScholarshipService {

    private static final Set<String> ALLOWED_STATUS_UPDATES = Set.of("PUBLISHED", "CLOSED", "ARCHIVED");

    private final UserRepository userRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ScholarshipRepository scholarshipRepository;
    private final ScholarshipTargetCourseRepository targetCourseRepository;
    private final ScholarshipPrioritySectorRepository prioritySectorRepository;
    private final ScholarshipRequirementRepository requirementRepository;
    private final ScholarshipEssayPromptRepository essayPromptRepository;
    private final AuditLogService auditLogService;
    private final ProviderScholarshipQueryService queryService;
    private final ScholarshipChildrenSyncService childrenSyncService;

    /** Returns scholarship KPIs for the signed-in provider. */
    @Transactional(readOnly = true)
    public ProviderScholarshipKpiResponse getKpis(Authentication authentication) {
        return queryService.getKpis(authentication);
    }

    /** Lists non-archived scholarships for the signed-in provider. */
    @Transactional(readOnly = true)
    public List<ProviderScholarshipSummaryResponse> listScholarships(Authentication authentication) {
        return queryService.listScholarships(authentication);
    }

    /** Lists non-archived scholarships for the given provider ID. */
    @Transactional(readOnly = true)
    public List<ProviderScholarshipSummaryResponse> listScholarshipsByProviderId(Long providerId) {
        return queryService.listScholarshipsByProviderId(providerId);
    }

    /** Returns full scholarship details for the signed-in provider. */
    @Transactional(readOnly = true)
    public ScholarshipResponse getScholarship(Long id, Authentication authentication) {
        return queryService.getScholarship(id, authentication);
    }

    /** Returns full scholarship details for the given provider ID. */
    @Transactional(readOnly = true)
    public ScholarshipResponse getScholarshipByProviderId(Long id, Long providerId) {
        return queryService.getScholarshipByProviderId(id, providerId);
    }

    /** Creates a new scholarship program as a draft or published listing. */
    @Transactional
    public ScholarshipResponse createScholarship(
            CreateScholarshipRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        User actor = resolveActor(authentication);
        ProviderProfile provider = providerProfileRepository.findById(actor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Provider profile not found."));

        boolean isPublish = Boolean.TRUE.equals(request.publish());
        validateRequest(request, isPublish);

        Scholarship scholarship = new Scholarship();
        scholarship.setProvider(provider);
        applyRequestFields(scholarship, request, isPublish);

        Scholarship saved = scholarshipRepository.save(scholarship);

        List<String> savedCourses = childrenSyncService.saveTargetCourses(saved, request.targetCourses());
        List<String> savedSectors = childrenSyncService.savePrioritySectors(saved, request.prioritySectors());
        List<RequirementResponse> savedReqs = childrenSyncService.saveRequirements(saved, request.requirements());
        List<EssayPromptResponse> savedPrompts = childrenSyncService.saveEssayPrompts(saved, request.essayPrompts());

        auditLogService.log(
                actor,
                isPublish ? "PUBLISH_SCHOLARSHIP" : "CREATE_SCHOLARSHIP_DRAFT",
                "SCHOLARSHIP",
                saved.getId(),
                null,
                Map.of(
                        "title", saved.getTitle(),
                        "status", saved.getStatus()
                ),
                isPublish ? "Published scholarship program" : "Saved scholarship program draft",
                httpRequest
        );

        return childrenSyncService.toResponse(saved, savedCourses, savedSectors, savedReqs, savedPrompts);
    }

    /** Updates an existing scholarship program and syncs its child lists. */
    @Transactional
    public ScholarshipResponse updateScholarship(
            Long id,
            CreateScholarshipRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        User actor = resolveActor(authentication);
        Scholarship scholarship = scholarshipRepository
                .findByIdAndProviderUserIdAndDeletedAtIsNull(id, actor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Scholarship program not found."));

        boolean isPublish = Boolean.TRUE.equals(request.publish());
        validateRequest(request, isPublish);

        String oldStatus = scholarship.getStatus();
        applyRequestFields(scholarship, request, isPublish);
        Scholarship saved = scholarshipRepository.save(scholarship);

        childrenSyncService.replaceCoursesAndSectors(saved.getId());

        List<String> savedCourses = childrenSyncService.saveTargetCourses(saved, request.targetCourses());
        List<String> savedSectors = childrenSyncService.savePrioritySectors(saved, request.prioritySectors());
        List<RequirementResponse> savedReqs = childrenSyncService.syncRequirements(saved, request.requirements());
        List<EssayPromptResponse> savedPrompts = childrenSyncService.syncEssayPrompts(saved, request.essayPrompts());

        auditLogService.log(
                actor,
                "UPDATE_SCHOLARSHIP",
                "SCHOLARSHIP",
                saved.getId(),
                Map.of("status", oldStatus),
                Map.of("title", saved.getTitle(), "status", saved.getStatus()),
                "Updated scholarship program",
                httpRequest
        );

        return childrenSyncService.toResponse(saved, savedCourses, savedSectors, savedReqs, savedPrompts);
    }

    /** Updates a scholarship's status to PUBLISHED, CLOSED, or ARCHIVED. */
    @Transactional
    public ProviderScholarshipSummaryResponse updateStatus(
            Long id,
            String rawStatus,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        User actor = resolveActor(authentication);
        Scholarship s = scholarshipRepository
                .findByIdAndProviderUserIdAndDeletedAtIsNull(id, actor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Scholarship program not found."));

        String nextStatus = rawStatus.trim().toUpperCase();
        if (!ALLOWED_STATUS_UPDATES.contains(nextStatus)) {
            throw new BadRequestException("Invalid scholarship status: " + rawStatus);
        }

        if ("PUBLISHED".equals(nextStatus)) {
            if (s.getDescription() == null || s.getDescription().isBlank()
                    || s.getSlotsAvailable() == null || s.getSlotsAvailable() < 1
                    || s.getApplicationStart() == null || s.getApplicationEnd() == null) {
                throw new BadRequestException("Complete description, slots, and application dates before publishing.");
            }
            if (requirementRepository.findByScholarshipIdOrderBySortOrderAsc(s.getId()).isEmpty()) {
                throw new BadRequestException("Add at least one required document before publishing.");
            }
            if (s.getPublishedAt() == null) {
                s.setPublishedAt(LocalDateTime.now());
            }
        }

        String oldStatus = s.getStatus();
        s.setStatus(nextStatus);
        Scholarship saved = scholarshipRepository.save(s);

        auditLogService.log(
                actor,
                "UPDATE_SCHOLARSHIP_STATUS",
                "SCHOLARSHIP",
                saved.getId(),
                Map.of("status", oldStatus),
                Map.of("status", nextStatus),
                "Updated scholarship program status",
                httpRequest
        );

        Map<Long, long[]> metrics = queryService.loadApplicationMetrics(actor.getId());
        long[] counts = metrics.getOrDefault(saved.getId(), new long[]{0L, 0L});
        List<String> courses = targetCourseRepository.findByScholarshipId(saved.getId())
                .stream()
                .map(ScholarshipTargetCourse::getCourseGroup)
                .toList();

        return new ProviderScholarshipSummaryResponse(
                saved.getId(),
                saved.getTitle(),
                saved.getStatus(),
                saved.getSlotsAvailable(),
                counts[1],
                counts[0],
                saved.getApplicationStart(),
                saved.getApplicationEnd(),
                saved.getYearLevel(),
                courses,
                saved.getCreatedAt()
        );
    }

    /** Creates a draft copy of an existing scholarship along with its child items. */
    @Transactional
    public ProviderScholarshipSummaryResponse duplicateScholarship(
            Long id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        User actor = resolveActor(authentication);
        ProviderProfile provider = providerProfileRepository.findById(actor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Provider profile not found."));
        Scholarship source = scholarshipRepository
                .findByIdAndProviderUserIdAndDeletedAtIsNull(id, actor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Scholarship program not found."));

        Scholarship copy = new Scholarship();
        copy.setProvider(provider);
        String baseTitle = source.getTitle() != null ? source.getTitle() : "Untitled Scholarship";
        String copyTitle = "Copy of " + baseTitle;
        copy.setTitle(copyTitle.length() > 200 ? copyTitle.substring(0, 200) : copyTitle);
        copy.setDescription(source.getDescription());
        copy.setSlotsAvailable(source.getSlotsAvailable());
        copy.setApplicationStart(source.getApplicationStart());
        copy.setApplicationEnd(source.getApplicationEnd());
        copy.setTuitionSubsidy(source.getTuitionSubsidy());
        copy.setMonthlyAllowance(source.getMonthlyAllowance());
        copy.setBookAllowance(source.getBookAllowance());
        copy.setEnforceMinGwa(source.getEnforceMinGwa());
        copy.setMinGwa(source.getMinGwa());
        copy.setMaxHouseholdIncome(source.getMaxHouseholdIncome());
        copy.setYearLevel(source.getYearLevel());
        copy.setResidencyType(source.getResidencyType());
        copy.setResidencyPsgcCode(source.getResidencyPsgcCode());
        copy.setStatus("DRAFT");
        copy.setPublishedAt(null);

        Scholarship saved = scholarshipRepository.save(copy);

        List<String> courses = targetCourseRepository.findByScholarshipId(source.getId())
                .stream()
                .map(ScholarshipTargetCourse::getCourseGroup)
                .toList();
        childrenSyncService.saveTargetCourses(saved, courses);

        List<String> sectors = prioritySectorRepository.findByScholarshipId(source.getId())
                .stream()
                .map(ScholarshipPrioritySector::getSector)
                .toList();
        childrenSyncService.savePrioritySectors(saved, sectors);

        List<CreateScholarshipRequest.RequirementItem> reqItems = requirementRepository
                .findByScholarshipIdOrderBySortOrderAsc(source.getId())
                .stream()
                .map(r -> new CreateScholarshipRequest.RequirementItem(r.getDocCode(), r.getLabel(), r.getIsCustom()))
                .toList();
        childrenSyncService.saveRequirements(saved, reqItems);

        List<String> prompts = essayPromptRepository
                .findByScholarshipIdOrderBySortOrderAsc(source.getId())
                .stream()
                .map(ScholarshipEssayPrompt::getPrompt)
                .toList();
        childrenSyncService.saveEssayPrompts(saved, prompts);

        auditLogService.log(
                actor,
                "DUPLICATE_SCHOLARSHIP",
                "SCHOLARSHIP",
                saved.getId(),
                null,
                Map.of("sourceId", source.getId(), "title", saved.getTitle()),
                "Duplicated scholarship program as draft",
                httpRequest
        );

        return new ProviderScholarshipSummaryResponse(
                saved.getId(),
                saved.getTitle(),
                saved.getStatus(),
                saved.getSlotsAvailable(),
                0L,
                0L,
                saved.getApplicationStart(),
                saved.getApplicationEnd(),
                saved.getYearLevel(),
                courses,
                saved.getCreatedAt()
        );
    }

    /** Soft-deletes a scholarship program owned by the signed-in provider. */
    @Transactional
    public void deleteScholarship(
            Long id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        User actor = resolveActor(authentication);
        Scholarship s = scholarshipRepository
                .findByIdAndProviderUserIdAndDeletedAtIsNull(id, actor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Scholarship program not found."));

        s.setDeletedAt(LocalDateTime.now());
        scholarshipRepository.save(s);

        auditLogService.log(
                actor,
                "DELETE_SCHOLARSHIP",
                "SCHOLARSHIP",
                s.getId(),
                Map.of("title", s.getTitle(), "status", s.getStatus()),
                null,
                "Deleted scholarship program",
                httpRequest
        );
    }

    private void applyRequestFields(
            Scholarship scholarship,
            CreateScholarshipRequest request,
            boolean isPublish
    ) {
        scholarship.setTitle(request.title().trim());
        scholarship.setDescription(trimToNull(request.description()));
        scholarship.setSlotsAvailable(request.slotsAvailable());
        scholarship.setApplicationStart(request.applicationStart());
        scholarship.setApplicationEnd(request.applicationEnd());
        scholarship.setTuitionSubsidy(request.tuitionSubsidy());
        scholarship.setMonthlyAllowance(request.monthlyAllowance());
        scholarship.setBookAllowance(request.bookAllowance());

        boolean enforceMinGwa = Boolean.TRUE.equals(request.enforceMinGwa());
        scholarship.setEnforceMinGwa(enforceMinGwa);
        scholarship.setMinGwa(enforceMinGwa ? request.minGwa() : null);
        scholarship.setMaxHouseholdIncome(request.maxHouseholdIncome());
        scholarship.setYearLevel(
                request.yearLevel() != null && !request.yearLevel().isBlank()
                        ? request.yearLevel().trim()
                        : "ANY"
        );
        scholarship.setResidencyType("NATIONWIDE");
        scholarship.setResidencyPsgcCode(null);
        scholarship.setStatus(isPublish ? "PUBLISHED" : "DRAFT");
        if (isPublish && scholarship.getPublishedAt() == null) {
            scholarship.setPublishedAt(LocalDateTime.now());
        }
    }

    private void validateRequest(CreateScholarshipRequest request, boolean isPublish) {
        if (request.applicationStart() != null
                && request.applicationEnd() != null
                && request.applicationEnd().isBefore(request.applicationStart())) {
            throw new BadRequestException("Application end date must be on or after the start date.");
        }

        if (Boolean.TRUE.equals(request.enforceMinGwa()) && request.minGwa() == null) {
            throw new BadRequestException("Minimum GWA is required when GWA enforcement is enabled.");
        }

        if (!isPublish) {
            return;
        }

        if (request.description() == null || request.description().isBlank()) {
            throw new BadRequestException("Program description is required before publishing.");
        }
        if (request.slotsAvailable() == null || request.slotsAvailable() < 1) {
            throw new BadRequestException("Slots available must be at least 1 before publishing.");
        }
        if (request.applicationStart() == null || request.applicationEnd() == null) {
            throw new BadRequestException("Application start and end dates are required before publishing.");
        }
        if (request.requirements() == null || request.requirements().isEmpty()) {
            throw new BadRequestException("Please select at least one required document before publishing.");
        }
    }

    private User resolveActor(Authentication authentication) {
        return userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(authentication.getName(), DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider user not found."));
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
