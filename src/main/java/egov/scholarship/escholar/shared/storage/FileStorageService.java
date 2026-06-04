package egov.scholarship.escholar.shared.storage;

import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Handles local filesystem storage for uploaded documents and photos with path-traversal
 * protection and MIME/size validation.
 */
@Service
public class FileStorageService {

    private static final long MAX_DOCUMENT_BYTES = 5L * 1024 * 1024; // 5 MB
    private static final long MAX_PHOTO_BYTES = 5L * 1024 * 1024;      // 5 MB

    private static final Set<String> ALLOWED_DOCUMENT_MIME_TYPES = Set.of(
            "application/pdf",
            "image/jpeg",
            "image/png",
            "image/webp"
    );

    private static final Set<String> ALLOWED_PHOTO_MIME_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp"
    );

    private static final Map<String, String> MIME_TO_EXTENSION = Map.of(
            "application/pdf", ".pdf",
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp"
    );

    private final Path rootLocation;

    public FileStorageService(@Value("${app.storage.upload-dir:uploads}") String uploadDir) {
        this.rootLocation = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    /** Creates the base upload directories on application startup. */
    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(rootLocation);
            Files.createDirectories(rootLocation.resolve("providers"));
            Files.createDirectories(rootLocation.resolve("photos"));
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize upload storage directories", ex);
        }
    }

    /** Validates and stores a verification document uploaded for a provider. */
    public String storeProviderDocument(Long providerId, MultipartFile file) {
        return store(file, "providers/" + providerId + "/documents", ALLOWED_DOCUMENT_MIME_TYPES, MAX_DOCUMENT_BYTES);
    }

    /** Validates and stores a logo or photo uploaded for a provider. */
    public String storeProviderPhoto(Long providerId, MultipartFile file) {
        return store(file, "providers/" + providerId + "/photos", ALLOWED_PHOTO_MIME_TYPES, MAX_PHOTO_BYTES);
    }

    /** Validates and stores a profile photo uploaded by an admin. */
    public String storeAdminPhoto(Long userId, MultipartFile file) {
        return store(file, "admins/" + userId + "/photos", ALLOWED_PHOTO_MIME_TYPES, MAX_PHOTO_BYTES);
    }

    /** Validates and stores a profile photo uploaded by a student. */
    public String storeStudentPhoto(Long userId, MultipartFile file) {
        return store(file, "students/" + userId + "/photos", ALLOWED_PHOTO_MIME_TYPES, MAX_PHOTO_BYTES);
    }

    /** Validates and stores a document uploaded for a student scholarship application. */
    public String storeApplicationDocument(Long applicationId, MultipartFile file) {
        return store(file, "applications/" + applicationId + "/documents", ALLOWED_DOCUMENT_MIME_TYPES, MAX_DOCUMENT_BYTES);
    }

    /** Loads a stored file as a readable resource after checking for path traversal. */
    public Resource loadAsResource(String relativePath) {
        try {
            Path resolved = resolveSafePath(relativePath);
            Resource resource = new UrlResource(resolved.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new ResourceNotFoundException("File not found");
            }
            return resource;
        } catch (MalformedURLException ex) {
            throw new ResourceNotFoundException("File not found");
        }
    }

    /** Deletes a stored file if it exists on disk. */
    public void deleteIfExists(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            return;
        }
        try {
            Path resolved = resolveSafePath(relativePath);
            Files.deleteIfExists(resolved);
        } catch (IOException ignored) {
            // Best-effort cleanup; DB soft-delete remains the source of truth
        }
    }

    private String store(
            MultipartFile file,
            String subDirectory,
            Set<String> allowedMimeTypes,
            long maxBytes
    ) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("File must not be empty.");
        }
        if (file.getSize() > maxBytes) {
            throw new BadRequestException("File exceeds maximum allowed size of " + (maxBytes / (1024 * 1024)) + " MB.");
        }

        String contentType = file.getContentType() != null
                ? file.getContentType().toLowerCase(Locale.ROOT)
                : "";
        if (!allowedMimeTypes.contains(contentType)) {
            throw new BadRequestException("Unsupported file type: " + contentType + ". Allowed: " + allowedMimeTypes);
        }

        String extension = MIME_TO_EXTENSION.getOrDefault(contentType, "");
        String generatedFilename = UUID.randomUUID() + extension;
        String relativePath = subDirectory + "/" + generatedFilename;

        Path targetFile = resolveSafePath(relativePath);
        try {
            Files.createDirectories(targetFile.getParent());
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, targetFile, StandardCopyOption.REPLACE_EXISTING);
            }
            return relativePath;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store file " + generatedFilename, ex);
        }
    }

    private Path resolveSafePath(String relativePath) {
        Path resolved = rootLocation.resolve(relativePath).normalize();
        if (!resolved.startsWith(rootLocation)) {
            throw new BadRequestException("Invalid file path.");
        }
        return resolved;
    }
}
