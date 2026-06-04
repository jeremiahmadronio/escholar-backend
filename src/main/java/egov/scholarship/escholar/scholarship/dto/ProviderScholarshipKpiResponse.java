package egov.scholarship.escholar.scholarship.dto;

/** Summary KPI counts and slot utilization for a provider's scholarships. */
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
