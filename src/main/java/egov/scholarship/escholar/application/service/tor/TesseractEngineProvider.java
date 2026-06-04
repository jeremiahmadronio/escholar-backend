package egov.scholarship.escholar.application.service.tor;

import jakarta.annotation.PostConstruct;
import net.sourceforge.tess4j.Tesseract;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/**
 * Initializes the Tess4J traineddata directory and creates configured Tesseract instances.
 */
@Component
public class TesseractEngineProvider {

    @Value("${app.storage.upload-dir:uploads}")
    private String uploadDir;

    private Path tessdataPath;

    @PostConstruct
    void initTessdata() {
        try {
            tessdataPath = Paths.get(uploadDir).toAbsolutePath().normalize().resolve("tessdata");
            Files.createDirectories(tessdataPath);
            Path target = tessdataPath.resolve("eng.traineddata");
            if (!Files.exists(target)) {
                ClassPathResource resource = new ClassPathResource("tessdata/eng.traineddata");
                if (resource.exists()) {
                    try (InputStream in = resource.getInputStream()) {
                        Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to initialize Tess4J tessdata directory", ex);
        }
    }

    /** Creates a new Tesseract instance configured with English traineddata. */
    public Tesseract createTesseract() {
        Tesseract tesseract = new Tesseract();
        tesseract.setDatapath(tessdataPath.toAbsolutePath().toString());
        tesseract.setLanguage("eng");
        return tesseract;
    }
}
