package egov.scholarship.escholar.application.dto;

public record StudentApplicationStatsResponse(
        long totalSubmitted,
        long underReview,
        long approved,
        long rejected
) {
}
