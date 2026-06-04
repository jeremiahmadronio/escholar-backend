package egov.scholarship.escholar.provider.service;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.provider.dto.ProviderResponse;
import egov.scholarship.escholar.provider.dto.ProviderResponse.ProviderDocumentResponse;
import egov.scholarship.escholar.provider.model.ProviderDocument;
import egov.scholarship.escholar.provider.model.ProviderProfile;
import egov.scholarship.escholar.provider.repository.ProviderDocumentRepository;
import egov.scholarship.escholar.provider.repository.ProviderProfileRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.exception.ForbiddenException;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shared provider lookup, authorization, and DTO-mapping helpers used across
 * provider services to avoid duplication.
 */
@Component
@RequiredArgsConstructor
public class ProviderSupport {

    public static final String ENTITY_PROVIDER = "PROVIDER";

    private final UserRepository userRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ProviderDocumentRepository providerDocumentRepository;

    /** Finds a non-hard-deleted provider profile by user ID. */
    public ProviderProfile findActiveProvider(Long providerId) {
        return providerProfileRepository.findByUserIdWithUser(providerId, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));
    }

    /** Resolves the authenticated user entity from the security context. */
    public User resolveCurrentUser(Authentication authentication) {
        return userRepository.findByEmailIgnoreCaseAndDeleteStageNot(authentication.getName(), DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found"));
    }

    /** Verifies that the caller is an admin or the owner of the provider profile. */
    public void enforceProviderAccess(ProviderProfile profile, Authentication authentication) {
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_ADMIN".equals(auth.getAuthority()));
        if (isAdmin) {
            return;
        }
        if (!profile.getUser().getEmail().equalsIgnoreCase(authentication.getName())) {
            throw new ForbiddenException("You do not have permission to access this provider account.");
        }
    }

    /** Maps a provider profile along with its active documents into a response DTO. */
    public ProviderResponse toResponseWithDocuments(ProviderProfile profile) {
        List<ProviderDocumentResponse> documents = providerDocumentRepository
                .findAllActiveByProviderId(profile.getUserId())
                .stream()
                .map(this::toDocumentResponse)
                .toList();
        return toResponse(profile, documents);
    }

    /** Maps a provider profile and provided document list into a response DTO. */
    public ProviderResponse toResponse(ProviderProfile profile, List<ProviderDocumentResponse> documents) {
        User user = profile.getUser();
        String publicLogoUrl = (profile.getLogoUrl() != null && !profile.getLogoUrl().isBlank())
                ? "/api/providers/" + profile.getUserId() + "/logo"
                : null;

        return new ProviderResponse(
                profile.getUserId(),
                user.getEmail(),
                profile.getOrganizationName(),
                profile.getOrganizationType(),
                profile.getParentAgency(),
                profile.getRegistrationNo(),
                profile.getTin(),
                profile.getStreet(),
                profile.getBarangay(),
                profile.getCity(),
                profile.getProvince(),
                profile.getZipCode(),
                profile.getPsgcCode(),
                profile.getWebsite(),
                profile.getDescription(),
                profile.getRepresentativeName(),
                profile.getDesignation(),
                profile.getContactPhone(),
                publicLogoUrl,
                user.getStatus().name(),
                profile.getCreatedAt(),
                documents
        );
    }

    /** Maps a provider document entity into a response DTO. */
    public ProviderDocumentResponse toDocumentResponse(ProviderDocument doc) {
        return new ProviderDocumentResponse(
                doc.getId(),
                doc.getDocType(),
                doc.getOriginalFilename(),
                doc.getMimeType(),
                doc.getFileSizeBytes(),
                doc.getExpiresAt(),
                doc.getUploadedAt()
        );
    }

    /** Builds a map of key provider fields for before/after audit logging. */
    public Map<String, Object> snapshotProvider(User user, ProviderProfile profile) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("email", user.getEmail());
        snapshot.put("status", user.getStatus().name());
        snapshot.put("organizationName", profile.getOrganizationName());
        snapshot.put("organizationType", profile.getOrganizationType().name());
        snapshot.put("parentAgency", profile.getParentAgency());
        snapshot.put("barangay", profile.getBarangay());
        snapshot.put("city", profile.getCity());
        snapshot.put("province", profile.getProvince());
        snapshot.put("zipCode", profile.getZipCode());
        snapshot.put("psgcCode", profile.getPsgcCode());
        snapshot.put("website", profile.getWebsite());
        snapshot.put("representativeName", profile.getRepresentativeName());
        snapshot.put("designation", profile.getDesignation());
        return snapshot;
    }

    /** Trims a string and returns null if it is blank. */
    public String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
