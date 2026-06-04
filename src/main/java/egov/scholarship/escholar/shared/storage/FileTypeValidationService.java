package egov.scholarship.escholar.shared.storage;

import egov.scholarship.escholar.shared.exception.BadRequestException;
import org.apache.tika.Tika;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;

/**
 * Verifies uploaded file magic bytes using Apache Tika to prevent spoofed file extensions.
 */
@Service
public class FileTypeValidationService {

    public static final long MAX_APPLICATION_FILE_BYTES = 5L * 1024 * 1024; // 5 MB

    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "application/pdf",
            "image/jpeg",
            "image/png",
            "image/webp"
    );

    private final Tika tika = new Tika();

    /** Validates file size and detects the actual MIME type using Apache Tika. */
    public String validateAndDetectMimeType(MultipartFile file, String label) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Missing uploaded file for " + label + ".");
        }
        if (file.getSize() > MAX_APPLICATION_FILE_BYTES) {
            throw new BadRequestException(label + " exceeds the 5 MB file size limit.");
        }

        try (InputStream stream = file.getInputStream()) {
            String detectedMime = tika.detect(stream, file.getOriginalFilename());
            if (detectedMime == null || !ALLOWED_MIME_TYPES.contains(detectedMime)) {
                throw new BadRequestException(
                        label + " must be a valid PDF or photo (JPG, PNG, WEBP). Detected: " + detectedMime
                );
            }
            return detectedMime;
        } catch (IOException ex) {
            throw new BadRequestException("Unable to inspect uploaded file for " + label + ".");
        }
    }
}
