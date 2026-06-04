package egov.scholarship.escholar.provider.service;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserCredential;
import egov.scholarship.escholar.auth.repository.UserCredentialRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.provider.dto.CreateProviderRequest;
import egov.scholarship.escholar.provider.dto.ProviderResponse;
import egov.scholarship.escholar.provider.dto.ProviderResponse.ProviderDocumentResponse;
import egov.scholarship.escholar.provider.dto.ProviderSummaryResponse;
import egov.scholarship.escholar.provider.dto.UpdateProviderRequest;
import egov.scholarship.escholar.provider.model.ProviderProfile;
import egov.scholarship.escholar.provider.repository.ProviderDocumentRepository;
import egov.scholarship.escholar.provider.repository.ProviderProfileRepository;
import egov.scholarship.escholar.shared.audit.service.AuditLogService;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.OrganizationType;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ConflictException;
import egov.scholarship.escholar.shared.mail.AsyncMailService;
import egov.scholarship.escholar.shared.security.TemporaryPasswordGenerator;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Handles provider account creation, profile updates, and directory queries.
 */
@Service
@RequiredArgsConstructor
public class ProviderService {

    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ProviderDocumentRepository providerDocumentRepository;
    private final PasswordEncoder passwordEncoder;
    private final TemporaryPasswordGenerator temporaryPasswordGenerator;
    private final AuditLogService auditLogService;
    private final AsyncMailService asyncMailService;
    private final ProviderSupport providerSupport;

    /** Creates a new provider account with temporary credentials and emails login details. */
    @Transactional
    public ProviderResponse createProvider(
            CreateProviderRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        String normalizedEmail = request.email().trim().toLowerCase();

        if (userRepository.existsByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE)) {
            throw new ConflictException("This email is already in use.");
        }

        User creator = providerSupport.resolveCurrentUser(authentication);

        User user = new User();
        user.setEmail(normalizedEmail);
        user.setRole(Role.PROVIDER);
        user.setStatus(Status.ACTIVE);
        user.setEmailVerified(false);
        user.setMfaEnabled(true);
        user.setDeleteStage(DeleteStage.NONE);
        User savedUser = userRepository.save(user);

        boolean generatedTempPassword = request.password() == null || request.password().isBlank();
        String rawPassword = generatedTempPassword
                ? temporaryPasswordGenerator.generate()
                : request.password();

        UserCredential credential = UserCredential.builder()
                .user(savedUser)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .mustChangePassword(generatedTempPassword)
                .tempPasswordExpiresAt(generatedTempPassword ? LocalDateTime.now().plusDays(7) : null)
                .failedLoginAttempts(0)
                .createdBy(creator)
                .build();
        userCredentialRepository.save(credential);

        ProviderProfile profile = new ProviderProfile();
        profile.setUser(savedUser);
        applyProfileFields(
                profile,
                request.organizationName(),
                request.organizationType(),
                request.parentAgency(),
                request.registrationNo(),
                request.tin(),
                request.street(),
                request.barangay(),
                request.city(),
                request.province(),
                request.zipCode(),
                request.psgcCode(),
                request.website(),
                request.description(),
                request.representativeName(),
                request.designation(),
                request.contactPhone()
        );

        ProviderProfile savedProfile = providerProfileRepository.save(profile);

        auditLogService.log(
                creator,
                "CREATE_PROVIDER",
                ProviderSupport.ENTITY_PROVIDER,
                savedUser.getId(),
                null,
                providerSupport.snapshotProvider(savedUser, savedProfile),
                "Provider account created",
                httpRequest
        );

        if (generatedTempPassword) {
            asyncMailService.sendTextEmail(
                    savedUser.getEmail(),
                    "eScholar Provider Account Created - Temporary Password",
                    "Hello " + savedProfile.getRepresentativeName() + ",\n\n"
                            + "Your eScholar provider account for " + savedProfile.getOrganizationName()
                            + " has been created.\n\n"
                            + "Email: " + savedUser.getEmail() + "\n"
                            + "Temporary Password: " + rawPassword + "\n\n"
                            + "This temporary password expires in 7 days. "
                            + "Please sign in and change your password immediately."
            );
        }

        return providerSupport.toResponse(savedProfile, Collections.emptyList());
    }

    /** Updates an existing provider organization's details and logs the changes. */
    @Transactional
    public ProviderResponse updateProvider(
            Long providerId,
            UpdateProviderRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderProfile profile = providerSupport.findActiveProvider(providerId);
        providerSupport.enforceProviderAccess(profile, authentication);

        User actor = providerSupport.resolveCurrentUser(authentication);
        User user = profile.getUser();
        Map<String, Object> oldValues = providerSupport.snapshotProvider(user, profile);

        if (request.email() != null && !request.email().isBlank()) {
            String normalizedEmail = request.email().trim().toLowerCase();
            if (!normalizedEmail.equalsIgnoreCase(user.getEmail())) {
                if (userRepository.existsByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE)) {
                    throw new ConflictException("This email is already in use.");
                }
                user.setEmail(normalizedEmail);
                userRepository.save(user);
            }
        }

        applyProfileFields(
                profile,
                request.organizationName(),
                request.organizationType(),
                request.parentAgency(),
                request.registrationNo(),
                request.tin(),
                request.street(),
                request.barangay(),
                request.city(),
                request.province(),
                request.zipCode(),
                request.psgcCode(),
                request.website(),
                request.description(),
                request.representativeName(),
                request.designation(),
                request.contactPhone()
        );

        ProviderProfile savedProfile = providerProfileRepository.save(profile);

        auditLogService.log(
                actor,
                "UPDATE_PROVIDER",
                ProviderSupport.ENTITY_PROVIDER,
                providerId,
                oldValues,
                providerSupport.snapshotProvider(user, savedProfile),
                "Provider account updated",
                httpRequest
        );

        return providerSupport.toResponseWithDocuments(savedProfile);
    }

    /** Returns a provider's profile and active documents after checking access. */
    @Transactional(readOnly = true)
    public ProviderResponse getProvider(Long providerId, Authentication authentication) {
        ProviderProfile profile = providerSupport.findActiveProvider(providerId);
        providerSupport.enforceProviderAccess(profile, authentication);
        return providerSupport.toResponseWithDocuments(profile);
    }

    /** Returns a paginated list of active providers with their documents. */
    @Transactional(readOnly = true)
    public Page<ProviderResponse> listProviders(Pageable pageable) {
        Page<ProviderProfile> page = providerProfileRepository.findAllWithUser(
                DeleteStage.NONE,
                Status.ARCHIVE,
                pageable
        );
        List<Long> providerIds = page.getContent().stream()
                .map(ProviderProfile::getUserId)
                .toList();

        Map<Long, List<ProviderDocumentResponse>> docsByProviderId = providerIds.isEmpty()
                ? Collections.emptyMap()
                : providerDocumentRepository.findAllActiveByProviderIds(providerIds).stream()
                        .collect(Collectors.groupingBy(
                                doc -> doc.getProvider().getUserId(),
                                Collectors.mapping(providerSupport::toDocumentResponse, Collectors.toList())
                        ));

        return page.map(profile -> providerSupport.toResponse(
                profile,
                docsByProviderId.getOrDefault(profile.getUserId(), Collections.emptyList())
        ));
    }

    /** Returns a paginated provider summary table filtered by status and search text. */
    @Transactional(readOnly = true)
    public Page<ProviderSummaryResponse> listProviderTable(
            String search,
            String statusFilter,
            Pageable pageable
    ) {
        boolean filterBySearch = search != null && !search.isBlank();
        String searchPattern = filterBySearch
                ? "%" + search.trim().toLowerCase() + "%"
                : "";

        boolean filterByStatus = false;
        List<Status> statuses = List.of(Status.ACTIVE);

        if (statusFilter != null && !statusFilter.isBlank() && !"ALL".equalsIgnoreCase(statusFilter.trim())) {
            String normalized = statusFilter.trim().toUpperCase();
            if ("ACTIVE".equals(normalized)) {
                filterByStatus = true;
                statuses = List.of(Status.ACTIVE);
            } else if ("DISABLED".equals(normalized)) {
                filterByStatus = true;
                statuses = List.of(Status.INACTIVE, Status.LOCK);
            } else {
                try {
                    Status parsed = Status.valueOf(normalized);
                    if (parsed == Status.ARCHIVE) {
                        throw new BadRequestException("Archived providers are excluded from the active provider table.");
                    }
                    statuses = List.of(parsed);
                    filterByStatus = true;
                } catch (IllegalArgumentException ex) {
                    throw new BadRequestException("Invalid status filter: " + statusFilter);
                }
            }
        }

        return providerProfileRepository.findProviderTablePage(
                DeleteStage.NONE,
                Status.ARCHIVE,
                filterByStatus,
                statuses,
                filterBySearch,
                searchPattern,
                pageable
        );
    }

    private void applyProfileFields(
            ProviderProfile profile,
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
            String contactPhone
    ) {
        profile.setOrganizationName(organizationName.trim());
        profile.setOrganizationType(organizationType);
        profile.setParentAgency(providerSupport.trimToNull(parentAgency));
        profile.setRegistrationNo(providerSupport.trimToNull(registrationNo));
        profile.setTin(providerSupport.trimToNull(tin));
        profile.setStreet(providerSupport.trimToNull(street));
        profile.setBarangay(providerSupport.trimToNull(barangay));
        profile.setCity(providerSupport.trimToNull(city));
        profile.setProvince(providerSupport.trimToNull(province));
        profile.setZipCode(providerSupport.trimToNull(zipCode));
        profile.setPsgcCode(providerSupport.trimToNull(psgcCode));
        profile.setWebsite(providerSupport.trimToNull(website));
        profile.setDescription(providerSupport.trimToNull(description));
        profile.setRepresentativeName(representativeName.trim());
        profile.setDesignation(providerSupport.trimToNull(designation));
        profile.setContactPhone(providerSupport.trimToNull(contactPhone));
    }
}
