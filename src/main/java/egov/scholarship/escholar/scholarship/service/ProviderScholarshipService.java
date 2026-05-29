package egov.scholarship.escholar.scholarship.service;

import egov.scholarship.escholar.application.repository.ApplicationDocumentRepository;
import egov.scholarship.escholar.application.repository.ApplicationEssayAnswerRepository;
import egov.scholarship.escholar.application.repository.ApplicationRepository;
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
import egov.scholarship.escholar.scholarship.model.ScholarshipRequirement;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ProviderScholarshipService {

    private static final Set<String> ALLOWED_STATUS_UPDATES = Set.of("PUBLISHED", "CLOSED", "ARCHIVED");

    private final UserRepository userRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ScholarshipRepository scholarshipRepository;
    private final ApplicationDocumentRepository applicationDocumentRepository;
    private final ApplicationEssayAnswerRepository applicationEssayAnswerRepository;
    private final ScholarshipTargetCourseRepository targetCourseRepository;
    private final ScholarshipPrioritySectorRepository prioritySectorRepository;
    private final ScholarshipRequirementRepository requirementRepository;
    private final ScholarshipEssayPromptRepository essayPromptRepository;
    private final ApplicationRepository applicationRepository;
    private final AuditLogService auditLogService;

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

    @Transactional(readOnly = true)
    public List<ProviderScholarshipSummaryResponse> listScholarships(Authentication authentication) {
        ProviderProfile provider = resolveProvider(authentication);
        return listScholarshipsByProviderId(provider.getUserId());
    }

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

    @Transactional(readOnly = true)
    public ScholarshipResponse getScholarship(Long id, Authentication authentication) {
        ProviderProfile provider = resolveProvider(authentication);
        return getScholarshipByProviderId(id, provider.getUserId());
    }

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
                .map(r -> new RequirementResponse(
                        r.getId(),
                        r.getDocCode(),
                        r.getLabel(),
                        r.getIsCustom(),
                        r.getSortOrder()
                ))
                .toList();
        List<EssayPromptResponse> prompts = essayPromptRepository.findByScholarshipIdOrderBySortOrderAsc(s.getId())
                .stream()
                .map(p -> new EssayPromptResponse(
                        p.getId(),
                        p.getPrompt(),
                        p.getMaxWords(),
                        p.getSortOrder()
                ))
                .toList();

        return toResponse(s, courses, sectors, reqs, prompts);
    }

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

        List<String> savedCourses = saveTargetCourses(saved, request.targetCourses());
        List<String> savedSectors = savePrioritySectors(saved, request.prioritySectors());
        List<RequirementResponse> savedReqs = saveRequirements(saved, request.requirements());
        List<EssayPromptResponse> savedPrompts = saveEssayPrompts(saved, request.essayPrompts());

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

        return toResponse(saved, savedCourses, savedSectors, savedReqs, savedPrompts);
    }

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

        targetCourseRepository.deleteByScholarshipId(saved.getId());
        prioritySectorRepository.deleteByScholarshipId(saved.getId());
        targetCourseRepository.flush();
        prioritySectorRepository.flush();

        List<String> savedCourses = saveTargetCourses(saved, request.targetCourses());
        List<String> savedSectors = savePrioritySectors(saved, request.prioritySectors());
        List<RequirementResponse> savedReqs = syncRequirements(saved, request.requirements());
        List<EssayPromptResponse> savedPrompts = syncEssayPrompts(saved, request.essayPrompts());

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

        return toResponse(saved, savedCourses, savedSectors, savedReqs, savedPrompts);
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

        Map<Long, long[]> metrics = loadApplicationMetrics(actor.getId());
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
        saveTargetCourses(saved, courses);

        List<String> sectors = prioritySectorRepository.findByScholarshipId(source.getId())
                .stream()
                .map(ScholarshipPrioritySector::getSector)
                .toList();
        savePrioritySectors(saved, sectors);

        List<CreateScholarshipRequest.RequirementItem> reqItems = requirementRepository
                .findByScholarshipIdOrderBySortOrderAsc(source.getId())
                .stream()
                .map(r -> new CreateScholarshipRequest.RequirementItem(r.getDocCode(), r.getLabel(), r.getIsCustom()))
                .toList();
        saveRequirements(saved, reqItems);

        List<String> prompts = essayPromptRepository
                .findByScholarshipIdOrderBySortOrderAsc(source.getId())
                .stream()
                .map(ScholarshipEssayPrompt::getPrompt)
                .toList();
        saveEssayPrompts(saved, prompts);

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

    private User resolveActor(Authentication authentication) {
        return userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(authentication.getName(), DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider user not found."));
    }

    private ProviderProfile resolveProvider(Authentication authentication) {
        User actor = resolveActor(authentication);
        return providerProfileRepository.findById(actor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Provider profile not found."));
    }

    private Map<Long, long[]> loadApplicationMetrics(Long providerId) {
        Map<Long, long[]> map = new HashMap<>();
        for (Object[] row : applicationRepository.countApplicationMetricsByProvider(providerId)) {
            Long scholarshipId = ((Number) row[0]).longValue();
            long applicantCount = row[1] != null ? ((Number) row[1]).longValue() : 0L;
            long approvedCount = row[2] != null ? ((Number) row[2]).longValue() : 0L;
            map.put(scholarshipId, new long[]{applicantCount, approvedCount});
        }
        return map;
    }

    private ScholarshipResponse toResponse(
            Scholarship saved,
            List<String> courses,
            List<String> sectors,
            List<RequirementResponse> reqs,
            List<EssayPromptResponse> prompts
    ) {
        return new ScholarshipResponse(
                saved.getId(),
                saved.getTitle(),
                saved.getDescription(),
                saved.getSlotsAvailable(),
                saved.getApplicationStart(),
                saved.getApplicationEnd(),
                saved.getTuitionSubsidy(),
                saved.getMonthlyAllowance(),
                saved.getBookAllowance(),
                saved.getEnforceMinGwa(),
                saved.getMinGwa(),
                saved.getMaxHouseholdIncome(),
                saved.getYearLevel(),
                saved.getResidencyType(),
                saved.getStatus(),
                saved.getPublishedAt(),
                saved.getCreatedAt(),
                courses,
                sectors,
                reqs,
                prompts
        );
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

    private List<String> saveTargetCourses(Scholarship scholarship, List<String> rawCourses) {
        if (rawCourses == null || rawCourses.isEmpty()) {
            return List.of();
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String course : rawCourses) {
            if (course != null && !course.isBlank()) {
                unique.add(course.trim());
            }
        }
        List<ScholarshipTargetCourse> entities = new ArrayList<>();
        for (String course : unique) {
            ScholarshipTargetCourse item = new ScholarshipTargetCourse();
            item.setScholarship(scholarship);
            item.setCourseGroup(course);
            entities.add(item);
        }
        targetCourseRepository.saveAll(entities);
        return List.copyOf(unique);
    }

    private List<String> savePrioritySectors(Scholarship scholarship, List<String> rawSectors) {
        if (rawSectors == null || rawSectors.isEmpty()) {
            return List.of();
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String sector : rawSectors) {
            if (sector != null && !sector.isBlank()) {
                unique.add(sector.trim());
            }
        }
        List<ScholarshipPrioritySector> entities = new ArrayList<>();
        for (String sector : unique) {
            ScholarshipPrioritySector item = new ScholarshipPrioritySector();
            item.setScholarship(scholarship);
            item.setSector(sector);
            entities.add(item);
        }
        prioritySectorRepository.saveAll(entities);
        return List.copyOf(unique);
    }

    private List<RequirementResponse> saveRequirements(
            Scholarship scholarship,
            List<CreateScholarshipRequest.RequirementItem> rawRequirements
    ) {
        if (rawRequirements == null || rawRequirements.isEmpty()) {
            return List.of();
        }
        List<ScholarshipRequirement> entities = new ArrayList<>();
        Set<String> seenDocCodes = new LinkedHashSet<>();
        int sortOrder = 0;

        for (CreateScholarshipRequest.RequirementItem req : rawRequirements) {
            if (req == null || req.label() == null || req.label().isBlank()) {
                continue;
            }
            boolean isCustom = Boolean.TRUE.equals(req.isCustom());
            String docCode = req.docCode() != null && !req.docCode().isBlank()
                    ? req.docCode().trim()
                    : "CUSTOM_" + (sortOrder + 1);
            if (!seenDocCodes.add(docCode)) {
                continue;
            }

            ScholarshipRequirement entity = new ScholarshipRequirement();
            entity.setScholarship(scholarship);
            entity.setDocCode(docCode);
            entity.setLabel(req.label().trim());
            entity.setIsCustom(isCustom);
            entity.setAllowedTypes("PDF,IMAGE");
            entity.setMaxSizeMb(10);
            entity.setSortOrder(sortOrder++);
            entities.add(entity);
        }

        List<ScholarshipRequirement> saved = requirementRepository.saveAll(entities);
        return saved.stream()
                .map(r -> new RequirementResponse(
                        r.getId(),
                        r.getDocCode(),
                        r.getLabel(),
                        r.getIsCustom(),
                        r.getSortOrder()
                ))
                .toList();
    }

    private List<RequirementResponse> syncRequirements(
            Scholarship scholarship,
            List<CreateScholarshipRequest.RequirementItem> rawRequirements
    ) {
        List<ScholarshipRequirement> existingList =
                requirementRepository.findByScholarshipIdOrderBySortOrderAsc(scholarship.getId());
        Map<String, ScholarshipRequirement> existingByDocCode = new HashMap<>();
        for (ScholarshipRequirement existing : existingList) {
            existingByDocCode.put(existing.getDocCode(), existing);
        }

        List<ScholarshipRequirement> toSave = new ArrayList<>();
        Set<String> seenDocCodes = new LinkedHashSet<>();
        int sortOrder = 0;

        if (rawRequirements != null) {
            for (CreateScholarshipRequest.RequirementItem req : rawRequirements) {
                if (req == null || req.label() == null || req.label().isBlank()) {
                    continue;
                }
                boolean isCustom = Boolean.TRUE.equals(req.isCustom());
                String docCode = req.docCode() != null && !req.docCode().isBlank()
                        ? req.docCode().trim()
                        : "CUSTOM_" + (sortOrder + 1);
                if (!seenDocCodes.add(docCode)) {
                    continue;
                }

                ScholarshipRequirement entity = existingByDocCode.remove(docCode);
                if (entity == null) {
                    entity = new ScholarshipRequirement();
                    entity.setScholarship(scholarship);
                    entity.setDocCode(docCode);
                    entity.setAllowedTypes("PDF,IMAGE");
                    entity.setMaxSizeMb(10);
                }
                entity.setLabel(req.label().trim());
                entity.setIsCustom(isCustom);
                entity.setSortOrder(sortOrder++);
                toSave.add(entity);
            }
        }

        for (ScholarshipRequirement removed : existingByDocCode.values()) {
            if (applicationDocumentRepository.existsByRequirementId(removed.getId())) {
                throw new BadRequestException(
                        "Cannot remove requirement \"" + removed.getLabel()
                                + "\" because students have already submitted documents for it."
                );
            }
            requirementRepository.delete(removed);
        }
        requirementRepository.flush();

        List<ScholarshipRequirement> saved = requirementRepository.saveAll(toSave);
        return saved.stream()
                .map(r -> new RequirementResponse(
                        r.getId(),
                        r.getDocCode(),
                        r.getLabel(),
                        r.getIsCustom(),
                        r.getSortOrder()
                ))
                .toList();
    }

    private List<EssayPromptResponse> syncEssayPrompts(Scholarship scholarship, List<String> rawPrompts) {
        List<ScholarshipEssayPrompt> existingList =
                essayPromptRepository.findByScholarshipIdOrderBySortOrderAsc(scholarship.getId());
        Map<String, ScholarshipEssayPrompt> existingByPrompt = new HashMap<>();
        for (ScholarshipEssayPrompt existing : existingList) {
            existingByPrompt.put(existing.getPrompt().trim(), existing);
        }

        List<ScholarshipEssayPrompt> toSave = new ArrayList<>();
        int sortOrder = 0;

        if (rawPrompts != null) {
            for (String prompt : rawPrompts) {
                if (prompt == null || prompt.isBlank()) {
                    continue;
                }
                if (sortOrder >= 5) {
                    break;
                }
                String normalized = prompt.trim();
                ScholarshipEssayPrompt entity = existingByPrompt.remove(normalized);
                if (entity == null) {
                    entity = new ScholarshipEssayPrompt();
                    entity.setScholarship(scholarship);
                    entity.setPrompt(normalized);
                    entity.setMaxWords(500);
                }
                entity.setSortOrder(sortOrder++);
                toSave.add(entity);
            }
        }

        for (ScholarshipEssayPrompt removed : existingByPrompt.values()) {
            if (applicationEssayAnswerRepository.existsByPromptId(removed.getId())) {
                throw new BadRequestException(
                        "Cannot remove an essay prompt that already has student responses."
                );
            }
            essayPromptRepository.delete(removed);
        }
        essayPromptRepository.flush();

        List<ScholarshipEssayPrompt> saved = essayPromptRepository.saveAll(toSave);
        return saved.stream()
                .map(p -> new EssayPromptResponse(
                        p.getId(),
                        p.getPrompt(),
                        p.getMaxWords(),
                        p.getSortOrder()
                ))
                .toList();
    }

    private List<EssayPromptResponse> saveEssayPrompts(Scholarship scholarship, List<String> rawPrompts) {
        if (rawPrompts == null || rawPrompts.isEmpty()) {
            return List.of();
        }
        List<ScholarshipEssayPrompt> entities = new ArrayList<>();
        int sortOrder = 0;

        for (String prompt : rawPrompts) {
            if (prompt == null || prompt.isBlank()) {
                continue;
            }
            if (sortOrder >= 5) {
                break;
            }
            ScholarshipEssayPrompt entity = new ScholarshipEssayPrompt();
            entity.setScholarship(scholarship);
            entity.setPrompt(prompt.trim());
            entity.setMaxWords(500);
            entity.setSortOrder(sortOrder++);
            entities.add(entity);
        }

        List<ScholarshipEssayPrompt> saved = essayPromptRepository.saveAll(entities);
        return saved.stream()
                .map(p -> new EssayPromptResponse(
                        p.getId(),
                        p.getPrompt(),
                        p.getMaxWords(),
                        p.getSortOrder()
                ))
                .toList();
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
