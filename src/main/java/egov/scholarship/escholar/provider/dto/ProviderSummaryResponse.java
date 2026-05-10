package egov.scholarship.escholar.provider.dto;

import egov.scholarship.escholar.shared.enums.OrganizationType;
import egov.scholarship.escholar.shared.enums.Status;

import java.time.LocalDateTime;

/**
 * Lightweight row DTO for the paginated provider directory table.
 */
public record ProviderSummaryResponse(
        Long userId,
        String logoUrl,
        String organizationName,
        OrganizationType organizationType,
        String representativeName,
        String email,
        long programsCount,
        LocalDateTime createdAt,
        String accountStatus
) {
    public ProviderSummaryResponse(
            Long userId,
            String rawLogoPath,
            String organizationName,
            OrganizationType organizationType,
            String representativeName,
            String email,
            Long programsCount,
            LocalDateTime createdAt,
            Status status
    ) {
        this(
                userId,
                (rawLogoPath != null && !rawLogoPath.isBlank()) ? "/api/providers/" + userId + "/logo" : null,
                organizationName,
                organizationType,
                representativeName,
                email,
                programsCount != null ? programsCount : 0L,
                createdAt,
                status != null ? status.name() : null
        );
    }
}
