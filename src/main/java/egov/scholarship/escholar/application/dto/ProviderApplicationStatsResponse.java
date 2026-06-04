package egov.scholarship.escholar.application.dto;

/** Summary counts for the provider's applicant pipeline. */
public record ProviderApplicationStatsResponse(
        long totalApplicants,
        long underReview,
        long approved,
        long rejected
) {
}
