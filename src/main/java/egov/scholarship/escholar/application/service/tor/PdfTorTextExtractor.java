package egov.scholarship.escholar.application.service.tor;

import lombok.RequiredArgsConstructor;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.awt.image.BufferedImage;
import java.io.IOException;

/**
 * Extracts text from PDF documents using PDFBox, falling back to Tess4J OCR for scanned PDFs.
 */
@Component
@RequiredArgsConstructor
public class PdfTorTextExtractor implements TorTextExtractor {

    private static final int MIN_PDF_TEXT_LENGTH = 40;
    private static final int MAX_OCR_PAGES = 3;

    private final TesseractEngineProvider tesseractEngineProvider;

    /** Returns true when the detected MIME type is PDF. */
    @Override
    public boolean supports(String mimeType) {
        return "application/pdf".equals(mimeType);
    }

    /** Extracts text from PDF pages with PDFBox, falling back to OCR for scanned PDFs. */
    @Override
    public String extractText(byte[] pdfBytes) throws IOException, TesseractException {
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            String text = stripper.getText(document);
            if (text != null && text.replaceAll("\\s+", " ").trim().length() >= MIN_PDF_TEXT_LENGTH) {
                return text;
            }

            // Scanned PDF fallback: render pages and OCR with Tess4J
            PDFRenderer renderer = new PDFRenderer(document);
            StringBuilder ocrText = new StringBuilder();
            int pages = Math.min(document.getNumberOfPages(), MAX_OCR_PAGES);
            Tesseract tesseract = tesseractEngineProvider.createTesseract();
            for (int i = 0; i < pages; i++) {
                BufferedImage image = renderer.renderImageWithDPI(i, 250, ImageType.RGB);
                ocrText.append(tesseract.doOCR(image)).append('\n');
            }
            return ocrText.toString();
        }
    }
}
