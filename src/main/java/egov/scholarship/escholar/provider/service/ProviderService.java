package egov.scholarship.escholar.provider.service;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserCredential;
import egov.scholarship.escholar.auth.repository.UserCredentialRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.provider.dto.AccountStatusRemarksRequest;
import egov.scholarship.escholar.provider.dto.CreateProviderRequest;
import egov.scholarship.escholar.provider.dto.LockProviderRequest;
import egov.scholarship.escholar.provider.dto.ProviderResponse;
import egov.scholarship.escholar.provider.dto.ProviderResponse.ProviderDocumentResponse;
import egov.scholarship.escholar.provider.dto.ProviderSummaryResponse;
import egov.scholarship.escholar.provider.dto.UpdateProviderRequest;
import egov.scholarship.escholar.provider.model.ProviderDocument;
import egov.scholarship.escholar.provider.model.ProviderProfile;
import egov.scholarship.escholar.provider.repository.ProviderDocumentRepository;
import egov.scholarship.escholar.provider.repository.ProviderProfileRepository;
import egov.scholarship.escholar.shared.audit.service.AuditLogService;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.DocType;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ConflictException;
import egov.scholarship.escholar.shared.exception.ForbiddenException;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import egov.scholarship.escholar.shared.mail.AsyncMailService;
import egov.scholarship.escholar.shared.storage.FileStorageService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProviderService {

    private static final String ENTITY_PROVIDER = "PROVIDER";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final String SPECIAL = "!@#$%^&*";
    private static final String ALL_PASSWORD_CHARS = UPPER + LOWER + DIGITS + SPECIAL;

    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ProviderDocumentRepository providerDocumentRepository;
    private final PasswordEncoder passwordEncoder;
    private final FileStorageService fileStorageService;
    private final AuditLogService auditLogService;
    private final AsyncMailService asyncMailService;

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

        User creator = resolveCurrentUser(authentication);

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
                ? generateTemporaryPassword()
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
                ENTITY_PROVIDER,
                savedUser.getId(),
                null,
                snapshotProvider(savedUser, savedProfile),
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

        return toResponse(savedProfile, Collections.emptyList());
    }

    @Transactional
    public ProviderResponse updateProvider(
            Long providerId,
            UpdateProviderRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUser(providerId, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        enforceProviderAccess(profile, authentication);
        User actor = resolveCurrentUser(authentication);
        User user = profile.getUser();

        Map<String, Object> oldValues = snapshotProvider(user, profile);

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
                ENTITY_PROVIDER,
                providerId,
                oldValues,
                snapshotProvider(user, savedProfile),
                "Provider account updated",
                httpRequest
        );

        List<ProviderDocumentResponse> documents = providerDocumentRepository
                .findAllActiveByProviderId(providerId)
                .stream()
                .map(this::toDocumentResponse)
                .toList();

        return toResponse(savedProfile, documents);
    }

    @Transactional
    public ProviderResponse lockProvider(
            Long providerId,
            LockProviderRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUser(providerId, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        User actor = resolveCurrentUser(authentication);
        User user = profile.getUser();
        UserCredential credential = userCredentialRepository.findById(providerId).orElse(null);

        LocalDateTime previousLockUntil = credential != null ? credential.getLockedUntil() : null;
        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("status", user.getStatus().name());
        oldValues.put("statusRemarks", user.getStatusRemarks());
        oldValues.put("lockedUntil", previousLockUntil);

        String remarks = request != null ? trimToNull(request.remarks()) : null;
        LocalDateTime lockUntil = request != null ? request.lockUntil() : null;

        user.setStatus(Status.LOCK);
        user.setStatusRemarks(remarks);
        userRepository.save(user);

        if (credential != null) {
            credential.setLockedUntil(lockUntil);
            userCredentialRepository.save(credential);
        }

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("status", user.getStatus().name());
        newValues.put("statusRemarks", user.getStatusRemarks());
        newValues.put("lockedUntil", lockUntil);

        auditLogService.log(
                actor,
                "LOCK_PROVIDER",
                ENTITY_PROVIDER,
                providerId,
                oldValues,
                newValues,
                remarks != null ? remarks : "Provider account locked",
                httpRequest
        );

        return toResponseWithDocuments(profile);
    }

    @Transactional
    public ProviderResponse archiveProvider(
            Long providerId,
            AccountStatusRemarksRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUser(providerId, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        User actor = resolveCurrentUser(authentication);
        User user = profile.getUser();

        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("status", user.getStatus().name());
        oldValues.put("statusRemarks", user.getStatusRemarks());

        String remarks = request != null ? trimToNull(request.remarks()) : null;
        user.setStatus(Status.ARCHIVE);
        user.setStatusRemarks(remarks);
        userRepository.save(user);

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("status", user.getStatus().name());
        newValues.put("statusRemarks", user.getStatusRemarks());

        auditLogService.log(
                actor,
                "ARCHIVE_PROVIDER",
                ENTITY_PROVIDER,
                providerId,
                oldValues,
                newValues,
                remarks != null ? remarks : "Provider account archived",
                httpRequest
        );

        return toResponseWithDocuments(profile);
    }

    @Transactional
    public ProviderResponse temporaryDeleteProvider(
            Long providerId,
            AccountStatusRemarksRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUser(providerId, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        User user = profile.getUser();
        if (user.getDeleteStage() == DeleteStage.SOFT_DELETE) {
            throw new BadRequestException("Provider account is already temporarily deleted.");
        }

        User actor = resolveCurrentUser(authentication);
        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("status", user.getStatus().name());
        oldValues.put("deleteStage", user.getDeleteStage().name());
        oldValues.put("deletedAt", user.getDeletedAt());

        String remarks = request != null ? trimToNull(request.remarks()) : null;
        user.setDeleteStage(DeleteStage.SOFT_DELETE);
        user.setDeletedAt(LocalDateTime.now());
        user.setStatus(Status.INACTIVE);
        user.setStatusRemarks(remarks);
        userRepository.save(user);

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("status", user.getStatus().name());
        newValues.put("deleteStage", user.getDeleteStage().name());
        newValues.put("deletedAt", user.getDeletedAt());

        auditLogService.log(
                actor,
                "TEMP_DELETE_PROVIDER",
                ENTITY_PROVIDER,
                providerId,
                oldValues,
                newValues,
                remarks != null ? remarks : "Provider account temporarily deleted",
                httpRequest
        );

        return toResponseWithDocuments(profile);
    }

    @Transactional
    public ProviderResponse permanentDeleteProvider(
            Long providerId,
            AccountStatusRemarksRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUser(providerId, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        User actor = resolveCurrentUser(authentication);
        User user = profile.getUser();

        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("status", user.getStatus().name());
        oldValues.put("deleteStage", user.getDeleteStage().name());
        oldValues.put("deletedAt", user.getDeletedAt());
        oldValues.put("purgedAt", user.getPurgedAt());

        LocalDateTime now = LocalDateTime.now();
        String remarks = request != null ? trimToNull(request.remarks()) : null;

        user.setDeleteStage(DeleteStage.HARD_DELETE);
        if (user.getDeletedAt() == null) {
            user.setDeletedAt(now);
        }
        user.setPurgedAt(now);
        user.setStatus(Status.INACTIVE);
        user.setStatusRemarks(remarks);
        userRepository.save(user);

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("status", user.getStatus().name());
        newValues.put("deleteStage", user.getDeleteStage().name());
        newValues.put("deletedAt", user.getDeletedAt());
        newValues.put("purgedAt", user.getPurgedAt());

        auditLogService.log(
                actor,
                "PERMANENT_DELETE_PROVIDER",
                ENTITY_PROVIDER,
                providerId,
                oldValues,
                newValues,
                remarks != null ? remarks : "Provider account permanently deleted",
                httpRequest
        );

        return toResponseWithDocuments(profile);
    }

    @Transactional
    public ProviderResponse restoreProvider(
            Long providerId,
            AccountStatusRemarksRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUserAnyStage(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        User user = profile.getUser();
        if (user.getDeleteStage() == DeleteStage.HARD_DELETE) {
            throw new BadRequestException("Permanently deleted provider accounts cannot be restored.");
        }

        User actor = resolveCurrentUser(authentication);
        UserCredential credential = userCredentialRepository.findById(providerId).orElse(null);

        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("status", user.getStatus().name());
        oldValues.put("deleteStage", user.getDeleteStage().name());
        oldValues.put("deletedAt", user.getDeletedAt());
        oldValues.put("lockedUntil", credential != null ? credential.getLockedUntil() : null);

        String remarks = request != null ? trimToNull(request.remarks()) : null;
        user.setStatus(Status.ACTIVE);
        user.setDeleteStage(DeleteStage.NONE);
        user.setDeletedAt(null);
        user.setStatusRemarks(remarks);
        userRepository.save(user);

        if (credential != null) {
            credential.setLockedUntil(null);
            credential.setFailedLoginAttempts(0);
            userCredentialRepository.save(credential);
        }

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("status", user.getStatus().name());
        newValues.put("deleteStage", user.getDeleteStage().name());
        newValues.put("deletedAt", null);
        newValues.put("lockedUntil", null);

        auditLogService.log(
                actor,
                "RESTORE_PROVIDER",
                ENTITY_PROVIDER,
                providerId,
                oldValues,
                newValues,
                remarks != null ? remarks : "Provider account restored",
                httpRequest
        );

        return toResponseWithDocuments(profile);
    }

    @Transactional(readOnly = true)
    public ProviderResponse getProvider(Long providerId, Authentication authentication) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUser(providerId, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        enforceProviderAccess(profile, authentication);

        List<ProviderDocumentResponse> documents = providerDocumentRepository
                .findAllActiveByProviderId(providerId)
                .stream()
                .map(this::toDocumentResponse)
                .toList();

        return toResponse(profile, documents);
    }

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
                                Collectors.mapping(this::toDocumentResponse, Collectors.toList())
                        ));

        return page.map(profile -> toResponse(
                profile,
                docsByProviderId.getOrDefault(profile.getUserId(), Collections.emptyList())
        ));
    }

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

    @Transactional
    public ProviderDocumentResponse uploadDocument(
            Long providerId,
            DocType docType,
            LocalDate expiresAt,
            MultipartFile file,
            Authentication authentication
    ) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUser(providerId, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        enforceProviderAccess(profile, authentication);
        User uploader = resolveCurrentUser(authentication);

        String storedPath = fileStorageService.storeProviderDocument(providerId, file);

        ProviderDocument document = new ProviderDocument();
        document.setProvider(profile);
        document.setDocType(docType);
        document.setOriginalFilename(file.getOriginalFilename() != null ? file.getOriginalFilename() : "document");
        document.setFilePath(storedPath);
        document.setMimeType(file.getContentType());
        document.setFileSizeBytes(file.getSize());
        document.setUploadedBy(uploader);
        document.setExpiresAt(expiresAt);

        ProviderDocument saved = providerDocumentRepository.save(document);
        return toDocumentResponse(saved);
    }

    @Transactional(readOnly = true)
    public DocumentDownload loadDocument(Long providerId, Long docId, Authentication authentication) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUser(providerId, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        enforceProviderAccess(profile, authentication);

        ProviderDocument document = providerDocumentRepository.findActiveByIdAndProviderId(docId, providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Provider document not found"));

        Resource resource = fileStorageService.loadAsResource(document.getFilePath());
        return new DocumentDownload(resource, document.getOriginalFilename(), document.getMimeType());
    }

    @Transactional
    public void deleteDocument(Long providerId, Long docId, Authentication authentication) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUser(providerId, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        enforceProviderAccess(profile, authentication);
        User actor = resolveCurrentUser(authentication);

        ProviderDocument document = providerDocumentRepository.findActiveByIdAndProviderId(docId, providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Provider document not found"));

        document.setDeletedAt(LocalDateTime.now());
        document.setDeletedBy(actor);
        providerDocumentRepository.save(document);
    }

    @Transactional
    public ProviderResponse uploadLogo(Long providerId, MultipartFile file, Authentication authentication) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUser(providerId, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        enforceProviderAccess(profile, authentication);

        String previousPath = profile.getLogoUrl();
        String newPath = fileStorageService.storeProviderPhoto(providerId, file);
        profile.setLogoUrl(newPath);
        ProviderProfile saved = providerProfileRepository.save(profile);

        if (previousPath != null && !previousPath.equals(newPath)) {
            fileStorageService.deleteIfExists(previousPath);
        }

        List<ProviderDocumentResponse> documents = providerDocumentRepository
                .findAllActiveByProviderId(providerId)
                .stream()
                .map(this::toDocumentResponse)
                .toList();

        return toResponse(saved, documents);
    }

    @Transactional(readOnly = true)
    public LogoDownload loadLogo(Long providerId) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUser(providerId, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        if (profile.getLogoUrl() == null || profile.getLogoUrl().isBlank()) {
            throw new ResourceNotFoundException("Provider logo not found");
        }
        Resource resource = fileStorageService.loadAsResource(profile.getLogoUrl());
        String path = profile.getLogoUrl().toLowerCase();
        MediaType mediaType = MediaType.IMAGE_JPEG;
        if (path.endsWith(".png")) {
            mediaType = MediaType.IMAGE_PNG;
        } else if (path.endsWith(".webp")) {
            mediaType = MediaType.parseMediaType("image/webp");
        }
        return new LogoDownload(resource, mediaType);
    }

    private User resolveCurrentUser(Authentication authentication) {
        return userRepository.findByEmailIgnoreCaseAndDeleteStageNot(authentication.getName(), DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found"));
    }

    private void enforceProviderAccess(ProviderProfile profile, Authentication authentication) {
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_ADMIN".equals(auth.getAuthority()));
        if (isAdmin) {
            return;
        }
        String currentEmail = authentication.getName();
        if (!profile.getUser().getEmail().equalsIgnoreCase(currentEmail)) {
            throw new ForbiddenException("You do not have permission to access this provider account.");
        }
    }

    private ProviderResponse toResponse(ProviderProfile profile, List<ProviderDocumentResponse> documents) {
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

    private ProviderDocumentResponse toDocumentResponse(ProviderDocument doc) {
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

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private ProviderResponse toResponseWithDocuments(ProviderProfile profile) {
        List<ProviderDocumentResponse> documents = providerDocumentRepository
                .findAllActiveByProviderId(profile.getUserId())
                .stream()
                .map(this::toDocumentResponse)
                .toList();
        return toResponse(profile, documents);
    }

    private void applyProfileFields(
            ProviderProfile profile,
            String organizationName,
            egov.scholarship.escholar.shared.enums.OrganizationType organizationType,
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
        profile.setParentAgency(trimToNull(parentAgency));
        profile.setRegistrationNo(trimToNull(registrationNo));
        profile.setTin(trimToNull(tin));
        profile.setStreet(trimToNull(street));
        profile.setBarangay(trimToNull(barangay));
        profile.setCity(trimToNull(city));
        profile.setProvince(trimToNull(province));
        profile.setZipCode(trimToNull(zipCode));
        profile.setPsgcCode(trimToNull(psgcCode));
        profile.setWebsite(trimToNull(website));
        profile.setDescription(trimToNull(description));
        profile.setRepresentativeName(representativeName.trim());
        profile.setDesignation(trimToNull(designation));
        profile.setContactPhone(trimToNull(contactPhone));
    }

    private Map<String, Object> snapshotProvider(User user, ProviderProfile profile) {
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

    private String generateTemporaryPassword() {
        List<Character> chars = new ArrayList<>(12);
        chars.add(UPPER.charAt(SECURE_RANDOM.nextInt(UPPER.length())));
        chars.add(LOWER.charAt(SECURE_RANDOM.nextInt(LOWER.length())));
        chars.add(DIGITS.charAt(SECURE_RANDOM.nextInt(DIGITS.length())));
        chars.add(SPECIAL.charAt(SECURE_RANDOM.nextInt(SPECIAL.length())));
        for (int i = 4; i < 12; i++) {
            chars.add(ALL_PASSWORD_CHARS.charAt(SECURE_RANDOM.nextInt(ALL_PASSWORD_CHARS.length())));
        }
        Collections.shuffle(chars, SECURE_RANDOM);
        StringBuilder sb = new StringBuilder(12);
        for (char c : chars) {
            sb.append(c);
        }
        return sb.toString();
    }

    public record DocumentDownload(Resource resource, String originalFilename, String mimeType) {
    }

    public record LogoDownload(Resource resource, MediaType mediaType) {
    }
}
