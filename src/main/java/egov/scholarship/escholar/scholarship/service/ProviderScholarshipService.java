package egov.scholarship.escholar.scholarship.service;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.provider.model.ProviderProfile;
import egov.scholarship.escholar.provider.repository.ProviderProfileRepository;
import egov.scholarship.escholar.scholarship.dto.CreateScholarshipRequest;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ProviderScholarshipService {

    private final UserRepository userRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ScholarshipRepository scholarshipRepository;
    private final ScholarshipTargetCourseRepository targetCourseRepository;
    private final ScholarshipPrioritySectorRepository prioritySectorRepository;
    private final ScholarshipRequirementRepository requirementRepository;
    private final ScholarshipEssayPromptRepository essayPromptRepository;
    private final AuditLogService auditLogService;

    @Transactional
    public ScholarshipResponse createScholarship(
            CreateScholarshipRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        User actor = userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(authentication.getName(), DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider user not found."));

        ProviderProfile provider = providerProfileRepository.findById(actor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Provider profile not found."));

        boolean isPublish = Boolean.TRUE.equals(request.publish());
        validateRequest(request, isPublish);

        Scholarship scholarship = new Scholarship();
        scholarship.setProvider(provider);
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
        scholarship.setPublishedAt(isPublish ? LocalDateTime.now() : null);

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
                savedCourses,
                savedSectors,
                savedReqs,
                savedPrompts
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
