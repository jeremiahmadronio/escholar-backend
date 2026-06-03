package egov.scholarship.escholar.application.service.tor;

import net.sourceforge.tess4j.TesseractException;

import java.io.IOException;

/**
 * Strategy interface for extracting raw text from uploaded TOR / grade slip documents.
 */
public interface TorTextExtractor {

    boolean supports(String mimeType);

    String extractText(byte[] bytes) throws IOException, TesseractException;
}
