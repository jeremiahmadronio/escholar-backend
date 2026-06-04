package egov.scholarship.escholar.scholarship.service;

import egov.scholarship.escholar.application.repository.ApplicationDocumentRepository;
import egov.scholarship.escholar.application.repository.ApplicationEssayAnswerRepository;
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
import egov.scholarship.escholar.scholarship.repository.ScholarshipRequirementRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipTargetCourseRepository;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Handles persistence and synchronization of scholarship child collections
 * (target courses, priority sectors, requirements, and essay prompts) and DTO mapping.
 */
@Service
@RequiredArgsConstructor
public class ScholarshipChildrenSyncService {

    private final ApplicationDocumentRepository applicationDocumentRepository;
    private final ApplicationEssayAnswerRepository applicationEssayAnswerRepository;
    private final ScholarshipTargetCourseRepository targetCourseRepository;
    private final ScholarshipPrioritySectorRepository prioritySectorRepository;
    private final ScholarshipRequirementRepository requirementRepository;
    private final ScholarshipEssayPromptRepository essayPromptRepository;

    /** Saves unique target course groups for a scholarship. */
    public List<String> saveTargetCourses(Scholarship scholarship, List<String> rawCourses) {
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

    /** Saves unique priority sectors for a scholarship. */
    public List<String> savePrioritySectors(Scholarship scholarship, List<String> rawSectors) {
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

    /** Clears existing target courses and priority sectors before re-saving on update. */
    public void replaceCoursesAndSectors(Long scholarshipId) {
        targetCourseRepository.deleteByScholarshipId(scholarshipId);
        prioritySectorRepository.deleteByScholarshipId(scholarshipId);
        targetCourseRepository.flush();
        prioritySectorRepository.flush();
    }

    /** Saves document requirement items for a newly created or duplicated scholarship. */
    public List<RequirementResponse> saveRequirements(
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
        return saved.stream().map(this::toRequirementResponse).toList();
    }

    /** Updates requirement items in place and blocks removal if student files reference them. */
    public List<RequirementResponse> syncRequirements(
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
        return saved.stream().map(this::toRequirementResponse).toList();
    }

    /** Saves up to 5 essay prompts for a newly created or duplicated scholarship. */
    public List<EssayPromptResponse> saveEssayPrompts(Scholarship scholarship, List<String> rawPrompts) {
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
        return saved.stream().map(this::toEssayPromptResponse).toList();
    }

    /** Updates essay prompts in place and blocks removal if student answers reference them. */
    public List<EssayPromptResponse> syncEssayPrompts(Scholarship scholarship, List<String> rawPrompts) {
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
        return saved.stream().map(this::toEssayPromptResponse).toList();
    }

    /** Maps a scholarship entity and its child lists into a full response DTO. */
    public ScholarshipResponse toResponse(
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

    /** Maps a requirement entity into a response item. */
    public RequirementResponse toRequirementResponse(ScholarshipRequirement r) {
        return new RequirementResponse(
                r.getId(),
                r.getDocCode(),
                r.getLabel(),
                r.getIsCustom(),
                r.getSortOrder()
        );
    }

    /** Maps an essay prompt entity into a response item. */
    public EssayPromptResponse toEssayPromptResponse(ScholarshipEssayPrompt p) {
        return new EssayPromptResponse(
                p.getId(),
                p.getPrompt(),
                p.getMaxWords(),
                p.getSortOrder()
        );
    }
}
