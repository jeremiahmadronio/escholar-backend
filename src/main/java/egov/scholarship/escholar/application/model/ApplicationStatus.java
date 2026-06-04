package egov.scholarship.escholar.application.model;

/** Possible lifecycle states of a scholarship application. */
public enum ApplicationStatus {
    DRAFT,
    PENDING,
    SUBMITTED,
    UNDER_REVIEW,
    APPROVED,
    REJECTED,
    CLOSED,
    CANCELLED
}
