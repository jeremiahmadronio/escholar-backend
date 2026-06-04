package egov.scholarship.escholar.application.dto;

/** Summary counts of submitted, under-review, approved, and rejected student applications. */
public record StudentApplicationStatsResponse(
        long totalSubmitted,
        long underReview,
        long approved,
        long rejected
) {
}
