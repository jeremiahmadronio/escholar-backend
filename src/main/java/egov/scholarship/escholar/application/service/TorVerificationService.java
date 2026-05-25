package egov.scholarship.escholar.application.service;

import egov.scholarship.escholar.application.dto.TorVerificationResponse;
import egov.scholarship.escholar.scholarship.model.Scholarship;
import egov.scholarship.escholar.shared.storage.FileTypeValidationService;
import egov.scholarship.escholar.student.model.StudentProfile;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class TorVerificationService {

    private static final int MIN_PDF_TEXT_LENGTH = 40;
    private static final int MAX_OCR_PAGES = 3;

    private static final Pattern LABELED_GWA_PATTERN = Pattern.compile(
            "(?is)(?:cumulative\\s+gwa|cum\\.?\\s*gwa|general\\s+weighted\\s+average(?:\\s*\\(gwa\\))?|grade\\s+point\\s+average(?:\\s*\\(gpa\\))?|weighted\\s+average|g\\.?w\\.?a\\.?|g\\.?p\\.?a\\.?|grade\\s+average)\\s*[:\\-=]?\\s*([1-5]\\.\\d{1,3})"
    );
    private static final Pattern LABELED_NAME_PATTERN = Pattern.compile(
            "(?im)^\\s*(?:student(?:'s)?\\s+name|name\\s+of\\s+student|applicant\\s+name|full\\s+name|name)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern LABELED_SCHOOL_PATTERN = Pattern.compile(
            "(?im)^\\s*(?:school|university|institution|college)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern LABELED_COURSE_PATTERN = Pattern.compile(
            "(?im)^\\s*(?:course|program|degree)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern LABELED_YEAR_PATTERN = Pattern.compile(
            "(?im)^\\s*(?:year\\s+level|year)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern TRAILING_LABEL_PATTERN = Pattern.compile(
            "(?i)\\s+(?:student\\s+no\\.?|id\\s+no\\.?|course|program|degree|year\\s+level|year|semester|term|academic\\s+year|school\\s+year|date|gwa|gpa)\\s*[:\\-].*$"
    );

    private final FileTypeValidationService fileTypeValidationService;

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

    public TorVerificationResponse verifyTor(
            MultipartFile torFile,
            StudentProfile student,
            Scholarship scholarship
    ) {
        String mimeType = fileTypeValidationService.validateAndDetectMimeType(
                torFile,
                "TOR / Grade Slip"
        );

        String rawText;
        try {
            byte[] bytes = torFile.getBytes();
            rawText = "application/pdf".equals(mimeType)
                    ? extractTextFromPdf(bytes)
                    : extractTextFromImage(bytes);
        } catch (IOException | TesseractException ex) {
            return rejected("Cannot read TOR / Grade Slip. Please upload a clearer PDF or photo.");
        }

        String normalizedText = normalizeWhitespace(rawText);
        if (normalizedText.length() < 15) {
            return rejected("Cannot read TOR / Grade Slip. Please upload a clearer PDF or photo.");
        }

        String lowerText = normalizedText.toLowerCase(Locale.ROOT);

        String extractedName = extractByPattern(LABELED_NAME_PATTERN, rawText);
        boolean nameMatches = matchesStudentName(extractedName, lowerText, student);
        if (extractedName == null && nameMatches) {
            extractedName = formatProfileName(student);
        }

        BigDecimal extractedGwa = extractGwa(rawText);
        String extractedSchool = extractByPattern(LABELED_SCHOOL_PATTERN, rawText);
        String extractedCourse = extractByPattern(LABELED_COURSE_PATTERN, rawText);
        String extractedYearLevel = extractByPattern(LABELED_YEAR_PATTERN, rawText);

        // 1. Evaluate Hard Gates (Name + GWA readability only)
        List<String> hardErrors = new ArrayList<>();
        if (!nameMatches) {
            hardErrors.add("Student name on the uploaded TOR does not match your registered profile.");
        }

        if (extractedGwa == null) {
            hardErrors.add("Unable to read GWA from the uploaded TOR / Grade Slip.");
        }

        if (!hardErrors.isEmpty()) {
            String summaryMessage = hardErrors.size() == 1
                    ? hardErrors.getFirst()
                    : "TOR verification failed. Please check the issues below:";
            return new TorVerificationResponse(
                    true,
                    false,
                    "REJECTED",
                    summaryMessage,
                    extractedName,
                    extractedGwa,
                    extractedSchool,
                    extractedCourse,
                    extractedYearLevel,
                    hardErrors
            );
        }

        // 2. Soft / Priority Checks: Scholarship GWA cutoff, Profile GWA, School, Course, Year Level
        List<String> mismatchNotes = new ArrayList<>();

        if (Boolean.TRUE.equals(scholarship.getEnforceMinGwa())
                && scholarship.getMinGwa() != null
                && extractedGwa.compareTo(scholarship.getMinGwa()) > 0) {
            mismatchNotes.add("TOR GWA (" + extractedGwa + ") does not meet the scholarship minimum GWA (" + scholarship.getMinGwa() + ")");
        }

        if (student.getGpa() != null) {
            BigDecimal diff = student.getGpa().subtract(extractedGwa).abs();
            if (diff.compareTo(new BigDecimal("0.05")) > 0) {
                mismatchNotes.add("TOR GWA (" + extractedGwa + ") differs from profile GWA (" + student.getGpa() + ")");
            }
        }

        boolean schoolMatched = containsSignificantTokens(lowerText, student.getSchool());
        if (!schoolMatched) {
            mismatchNotes.add("Enrolled school could not be matched on TOR");
        }
        boolean courseMatched = containsSignificantTokens(lowerText, student.getCourse());
        if (!courseMatched) {
            mismatchNotes.add("Course/program could not be matched on TOR");
        }
        boolean yearMatched = matchesYearLevel(lowerText, student.getYearLevel());
        if (!yearMatched) {
            mismatchNotes.add("Year level could not be matched on TOR");
        }

        String resolvedSchool = extractedSchool != null ? extractedSchool : (schoolMatched ? student.getSchool() : null);
        String resolvedCourse = extractedCourse != null ? extractedCourse : (courseMatched ? student.getCourse() : null);
        String resolvedYearLevel = extractedYearLevel != null ? extractedYearLevel : (yearMatched ? student.getYearLevel() : null);

        if (mismatchNotes.isEmpty()) {
            return new TorVerificationResponse(
                    true,
                    true,
                    "FULL_MATCH",
                    "TOR verified — Name, GWA, and academic details match your profile.",
                    extractedName,
                    extractedGwa,
                    resolvedSchool,
                    resolvedCourse,
                    resolvedYearLevel,
                    List.of()
            );
        }

        return new TorVerificationResponse(
                true,
                true,
                "NEEDS_REVIEW",
                "Name & GWA verified. Some profile details could not be auto-matched and will be flagged for provider review.",
                extractedName,
                extractedGwa,
                resolvedSchool,
                resolvedCourse,
                resolvedYearLevel,
                mismatchNotes
        );
    }

    private String extractTextFromPdf(byte[] pdfBytes) throws IOException, TesseractException {
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            String text = stripper.getText(document);
            if (normalizeWhitespace(text).length() >= MIN_PDF_TEXT_LENGTH) {
                return text;
            }

            // Scanned PDF fallback: render pages and OCR with Tess4J
            PDFRenderer renderer = new PDFRenderer(document);
            StringBuilder ocrText = new StringBuilder();
            int pages = Math.min(document.getNumberOfPages(), MAX_OCR_PAGES);
            Tesseract tesseract = createTesseract();
            for (int i = 0; i < pages; i++) {
                BufferedImage image = renderer.renderImageWithDPI(i, 250, ImageType.RGB);
                ocrText.append(tesseract.doOCR(image)).append('\n');
            }
            return ocrText.toString();
        }
    }

    private String extractTextFromImage(byte[] imageBytes) throws IOException, TesseractException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(imageBytes));
        if (image == null) {
            throw new IOException("Unreadable image bytes");
        }
        return createTesseract().doOCR(image);
    }

    private Tesseract createTesseract() {
        Tesseract tesseract = new Tesseract();
        tesseract.setDatapath(tessdataPath.toAbsolutePath().toString());
        tesseract.setLanguage("eng");
        return tesseract;
    }

    private BigDecimal extractGwa(String text) {
        Matcher m = LABELED_GWA_PATTERN.matcher(text);
        if (m.find()) {
            try {
                BigDecimal val = new BigDecimal(m.group(1)).setScale(2, RoundingMode.HALF_UP);
                if (val.compareTo(new BigDecimal("1.00")) >= 0 && val.compareTo(new BigDecimal("5.00")) <= 0) {
                    return val;
                }
            } catch (NumberFormatException ignored) {
                // ignore malformed number
            }
        }
        return null;
    }

    private String extractByPattern(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        if (m.find()) {
            String val = TRAILING_LABEL_PATTERN.matcher(m.group(1)).replaceAll("").trim();
            return val.isEmpty() ? null : val;
        }
        return null;
    }

    private boolean containsSignificantTokens(String lowerDoc, String profileValue) {
        if (profileValue == null || profileValue.isBlank()) {
            return true;
        }
        String cleaned = profileValue.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ")
                .trim();
        String[] tokens = cleaned.split("\\s+");
        int significant = 0;
        int matched = 0;
        for (String token : tokens) {
            if (token.length() <= 2 || token.equals("the") || token.equals("and") || token.equals("for") || token.equals("of")) {
                continue;
            }
            significant++;
            if (lowerDoc.contains(token)) {
                matched++;
            }
        }
        if (significant == 0) {
            return true;
        }
        return matched >= Math.max(1, (int) Math.ceil(significant * 0.5));
    }

    private boolean matchesYearLevel(String lowerDoc, String yearLevel) {
        if (yearLevel == null || yearLevel.isBlank()) {
            return true;
        }
        String lowerYear = yearLevel.trim().toLowerCase(Locale.ROOT);
        if (lowerDoc.contains(lowerYear)) {
            return true;
        }
        if (lowerYear.contains("1st")) return lowerDoc.contains("first year") || lowerDoc.contains("1st yr");
        if (lowerYear.contains("2nd")) return lowerDoc.contains("second year") || lowerDoc.contains("2nd yr");
        if (lowerYear.contains("3rd")) return lowerDoc.contains("third year") || lowerDoc.contains("3rd yr");
        if (lowerYear.contains("4th")) return lowerDoc.contains("fourth year") || lowerDoc.contains("4th yr");
        if (lowerYear.contains("5th")) return lowerDoc.contains("fifth year") || lowerDoc.contains("5th yr");
        return false;
    }

    private TorVerificationResponse rejected(String message) {
        return new TorVerificationResponse(
                false,
                false,
                "REJECTED",
                message,
                null,
                null,
                null,
                null,
                null,
                List.of(message)
        );
    }

    private String formatProfileName(StudentProfile student) {
        StringBuilder sb = new StringBuilder();
        sb.append(student.getLastName().trim()).append(", ").append(student.getFirstName().trim());
        if (student.getMiddleName() != null && !student.getMiddleName().isBlank()) {
            sb.append(" ").append(student.getMiddleName().trim());
        }
        return sb.toString();
    }

    private boolean matchesStudentName(String extractedName, String lowerDoc, StudentProfile student) {
        String target = extractedName != null ? extractedName.toLowerCase(Locale.ROOT) : lowerDoc;
        String normalizedTarget = " " + target.replaceAll("[^a-z0-9\\s]", " ").replaceAll("\\s+", " ").trim() + " ";

        List<String> requiredTokens = new ArrayList<>();
        addNameTokens(requiredTokens, student.getFirstName());
        addNameTokens(requiredTokens, student.getLastName());

        if (requiredTokens.isEmpty()) {
            return false;
        }
        for (String token : requiredTokens) {
            if (!normalizedTarget.contains(" " + token + " ") && !lowerDoc.contains(token)) {
                return false;
            }
        }

        // If middle name is present in profile AND extractedName has > 2 tokens (e.g. includes middle name or initial), verify it matches
        String middle = student.getMiddleName() != null ? student.getMiddleName().trim() : "";
        if (!middle.isEmpty() && extractedName != null) {
            List<String> extractedTokens = new ArrayList<>();
            addNameTokens(extractedTokens, extractedName);
            String middleLower = middle.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            if (!middleLower.isEmpty() && extractedTokens.size() > requiredTokens.size()) {
                String middleInitial = middleLower.substring(0, 1);
                boolean middleMatched = normalizedTarget.contains(" " + middleLower + " ")
                        || normalizedTarget.contains(" " + middleInitial + " ");
                if (!middleMatched) {
                    return false;
                }
            }
        }
        return true;
    }

    private void addNameTokens(List<String> tokens, String raw) {
        if (raw == null || raw.isBlank()) return;
        String cleaned = raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", " ").trim();
        for (String part : cleaned.split("\\s+")) {
            if (part.length() >= 2) {
                tokens.add(part);
            }
        }
    }

    private String normalizeWhitespace(String value) {
        return value == null ? "" : value.replaceAll("\\s+", " ").trim();
    }
}
