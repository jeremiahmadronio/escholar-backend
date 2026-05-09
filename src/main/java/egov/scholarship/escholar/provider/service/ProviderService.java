package egov.scholarship.escholar.provider.service;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserCredential;
import egov.scholarship.escholar.auth.repository.UserCredentialRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.provider.dto.CreateProviderRequest;
import egov.scholarship.escholar.provider.dto.ProviderResponse;
import egov.scholarship.escholar.provider.dto.ProviderResponse.ProviderDocumentResponse;
import egov.scholarship.escholar.provider.dto.UpdateProviderRequest;
import egov.scholarship.escholar.provider.model.ProviderDocument;
import egov.scholarship.escholar.provider.model.ProviderProfile;
import egov.scholarship.escholar.provider.repository.ProviderDocumentRepository;
import egov.scholarship.escholar.provider.repository.ProviderProfileRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.DocType;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.ConflictException;
import egov.scholarship.escholar.shared.exception.ForbiddenException;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import egov.scholarship.escholar.shared.storage.FileStorageService;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProviderService {

    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ProviderDocumentRepository providerDocumentRepository;
    private final PasswordEncoder passwordEncoder;
    private final FileStorageService fileStorageService;

    @Transactional
    public ProviderResponse createProvider(CreateProviderRequest request, Authentication authentication) {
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

        UserCredential credential = UserCredential.builder()
                .user(savedUser)
                .passwordHash(passwordEncoder.encode(request.password()))
                .mustChangePassword(false)
                .failedLoginAttempts(0)
                .createdBy(creator)
                .build();
        userCredentialRepository.save(credential);

        ProviderProfile profile = new ProviderProfile();
        profile.setUser(savedUser);
        profile.setOrganizationName(request.organizationName().trim());
        profile.setOrganizationType(request.organizationType());
        profile.setParentAgency(trimToNull(request.parentAgency()));
        profile.setRegistrationNo(trimToNull(request.registrationNo()));
        profile.setTin(trimToNull(request.tin()));
        profile.setStreet(trimToNull(request.street()));
        profile.setBarangay(trimToNull(request.barangay()));
        profile.setCity(trimToNull(request.city()));
        profile.setProvince(trimToNull(request.province()));
        profile.setZipCode(trimToNull(request.zipCode()));
        profile.setPsgcCode(trimToNull(request.psgcCode()));
        profile.setWebsite(trimToNull(request.website()));
        profile.setDescription(trimToNull(request.description()));
        profile.setRepresentativeName(request.representativeName().trim());
        profile.setDesignation(trimToNull(request.designation()));
        profile.setContactPhone(trimToNull(request.contactPhone()));

        ProviderProfile savedProfile = providerProfileRepository.save(profile);
        return toResponse(savedProfile, Collections.emptyList());
    }

    @Transactional
    public ProviderResponse updateProvider(
            Long providerId,
            UpdateProviderRequest request,
            Authentication authentication
    ) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUser(providerId, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        enforceProviderAccess(profile, authentication);

        User user = profile.getUser();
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

        profile.setOrganizationName(request.organizationName().trim());
        profile.setOrganizationType(request.organizationType());
        profile.setParentAgency(trimToNull(request.parentAgency()));
        profile.setRegistrationNo(trimToNull(request.registrationNo()));
        profile.setTin(trimToNull(request.tin()));
        profile.setStreet(trimToNull(request.street()));
        profile.setBarangay(trimToNull(request.barangay()));
        profile.setCity(trimToNull(request.city()));
        profile.setProvince(trimToNull(request.province()));
        profile.setZipCode(trimToNull(request.zipCode()));
        profile.setPsgcCode(trimToNull(request.psgcCode()));
        profile.setWebsite(trimToNull(request.website()));
        profile.setDescription(trimToNull(request.description()));
        profile.setRepresentativeName(request.representativeName().trim());
        profile.setDesignation(trimToNull(request.designation()));
        profile.setContactPhone(trimToNull(request.contactPhone()));

        ProviderProfile savedProfile = providerProfileRepository.save(profile);
        List<ProviderDocumentResponse> documents = providerDocumentRepository
                .findAllActiveByProviderId(providerId)
                .stream()
                .map(this::toDocumentResponse)
                .toList();

        return toResponse(savedProfile, documents);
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
        Page<ProviderProfile> page = providerProfileRepository.findAllWithUser(DeleteStage.HARD_DELETE, pageable);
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

    public record DocumentDownload(Resource resource, String originalFilename, String mimeType) {
    }

    public record LogoDownload(Resource resource, MediaType mediaType) {
    }
}
