package egov.scholarship.escholar.provider.service;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.provider.dto.ProviderResponse;
import egov.scholarship.escholar.provider.dto.ProviderResponse.ProviderDocumentResponse;
import egov.scholarship.escholar.provider.model.ProviderDocument;
import egov.scholarship.escholar.provider.model.ProviderProfile;
import egov.scholarship.escholar.provider.repository.ProviderDocumentRepository;
import egov.scholarship.escholar.provider.repository.ProviderProfileRepository;
import egov.scholarship.escholar.shared.enums.DocType;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import egov.scholarship.escholar.shared.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Handles provider supporting document uploads/downloads/deletions and organization
 * logo storage.
 */
@Service
@RequiredArgsConstructor
public class ProviderFileService {

    private final ProviderProfileRepository providerProfileRepository;
    private final ProviderDocumentRepository providerDocumentRepository;
    private final FileStorageService fileStorageService;
    private final ProviderSupport providerSupport;

    /** Stores a verification document for a provider and logs the upload. */
    @Transactional
    public ProviderDocumentResponse uploadDocument(
            Long providerId,
            DocType docType,
            LocalDate expiresAt,
            MultipartFile file,
            Authentication authentication
    ) {
        ProviderProfile profile = providerSupport.findActiveProvider(providerId);
        providerSupport.enforceProviderAccess(profile, authentication);
        User uploader = providerSupport.resolveCurrentUser(authentication);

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
        return providerSupport.toDocumentResponse(saved);
    }

    /** Loads a provider verification document after checking access permissions. */
    @Transactional(readOnly = true)
    public DocumentDownload loadDocument(Long providerId, Long docId, Authentication authentication) {
        ProviderProfile profile = providerSupport.findActiveProvider(providerId);
        providerSupport.enforceProviderAccess(profile, authentication);

        ProviderDocument document = providerDocumentRepository.findActiveByIdAndProviderId(docId, providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Provider document not found"));

        Resource resource = fileStorageService.loadAsResource(document.getFilePath());
        return new DocumentDownload(resource, document.getOriginalFilename(), document.getMimeType());
    }

    /** Soft-deletes a provider verification document and logs who removed it. */
    @Transactional
    public void deleteDocument(Long providerId, Long docId, Authentication authentication) {
        ProviderProfile profile = providerSupport.findActiveProvider(providerId);
        providerSupport.enforceProviderAccess(profile, authentication);
        User actor = providerSupport.resolveCurrentUser(authentication);

        ProviderDocument document = providerDocumentRepository.findActiveByIdAndProviderId(docId, providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Provider document not found"));

        document.setDeletedAt(LocalDateTime.now());
        document.setDeletedBy(actor);
        providerDocumentRepository.save(document);
    }

    /** Uploads and replaces the provider organization's logo image. */
    @Transactional
    public ProviderResponse uploadLogo(Long providerId, MultipartFile file, Authentication authentication) {
        ProviderProfile profile = providerSupport.findActiveProvider(providerId);
        providerSupport.enforceProviderAccess(profile, authentication);

        String previousPath = profile.getLogoUrl();
        String newPath = fileStorageService.storeProviderPhoto(providerId, file);
        profile.setLogoUrl(newPath);
        ProviderProfile saved = providerProfileRepository.save(profile);

        if (previousPath != null && !previousPath.equals(newPath)) {
            fileStorageService.deleteIfExists(previousPath);
        }

        return providerSupport.toResponseWithDocuments(saved);
    }

    /** Loads the provider organization's stored logo as a downloadable resource. */
    @Transactional(readOnly = true)
    public LogoDownload loadLogo(Long providerId) {
        ProviderProfile profile = providerSupport.findActiveProvider(providerId);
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

    public record DocumentDownload(Resource resource, String originalFilename, String mimeType) {
    }

    public record LogoDownload(Resource resource, MediaType mediaType) {
    }
}
