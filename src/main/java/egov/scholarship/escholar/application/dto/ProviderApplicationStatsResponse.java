package egov.scholarship.escholar.application.dto;

public record ProviderApplicationStatsResponse(
        long totalApplicants,
        long underReview,
        long approved,
        long rejected
) {
}
