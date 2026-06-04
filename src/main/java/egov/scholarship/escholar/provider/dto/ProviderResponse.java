package egov.scholarship.escholar.provider.dto;

import egov.scholarship.escholar.shared.enums.DocType;
import egov.scholarship.escholar.shared.enums.OrganizationType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Full provider account, organization, and verification document details. */
public record ProviderResponse(
        Long userId,
        String email,
        String organizationName,
        OrganizationType organizationType,
        String parentAgency,
        String registrationNo,
        String tin,
        String street,
        String barangay,
        String city,
        String province,
        String zipCode,
        String psgcCode,
        String website,
        String description,
        String representativeName,
        String designation,
        String contactPhone,
        String logoUrl,
        String accountStatus,
        LocalDateTime createdAt,
        List<ProviderDocumentResponse> documents
) {
    public record ProviderDocumentResponse(
            Long id,
            DocType docType,
            String originalFilename,
            String mimeType,
            Long fileSizeBytes,
            LocalDate expiresAt,
            LocalDateTime uploadedAt
    ) {
    }
}
