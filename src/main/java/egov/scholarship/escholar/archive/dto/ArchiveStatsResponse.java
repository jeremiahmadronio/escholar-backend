package egov.scholarship.escholar.archive.dto;

/**
 * Aggregate counts for the admin archive management overview cards.
 */
public record ArchiveStatsResponse(
        long archivedCount,
        long recentlyDeletedCount,
        long archivedThisMonthCount,
        long deletedThisMonthCount
) {
    public ArchiveStatsResponse(
            Long archivedCount,
            Long recentlyDeletedCount,
            Long archivedThisMonthCount,
            Long deletedThisMonthCount
    ) {
        this(
                archivedCount != null ? archivedCount : 0L,
                recentlyDeletedCount != null ? recentlyDeletedCount : 0L,
                archivedThisMonthCount != null ? archivedThisMonthCount : 0L,
                deletedThisMonthCount != null ? deletedThisMonthCount : 0L
        );
    }
}
