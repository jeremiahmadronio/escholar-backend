package egov.scholarship.escholar.application.service.tor;

import lombok.RequiredArgsConstructor;
import net.sourceforge.tess4j.TesseractException;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/**
 * Extracts text from uploaded image documents using Tess4J OCR.
 */
@Component
@RequiredArgsConstructor
public class ImageOcrTorTextExtractor implements TorTextExtractor {

    private final TesseractEngineProvider tesseractEngineProvider;

    /** Returns true when the detected MIME type is an image format. */
    @Override
    public boolean supports(String mimeType) {
        return mimeType != null && mimeType.startsWith("image/");
    }

    /** Reads the image bytes and runs Tess4J OCR to extract text. */
    @Override
    public String extractText(byte[] imageBytes) throws IOException, TesseractException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(imageBytes));
        if (image == null) {
            throw new IOException("Unreadable image bytes");
        }
        return tesseractEngineProvider.createTesseract().doOCR(image);
    }
}
