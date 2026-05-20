package egov.scholarship.escholar.scholarship.dto;

public record ProviderScholarshipKpiResponse(
        long publishedPrograms,
        long draftPrograms,
        long pausedPrograms,
        long closedPrograms,
        long totalSlotsOffered,
        long totalApplicants,
        long filledSlots,
        double slotUtilizationPercent
) {
}
