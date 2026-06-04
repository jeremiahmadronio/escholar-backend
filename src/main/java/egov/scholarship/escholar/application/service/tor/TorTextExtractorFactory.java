package egov.scholarship.escholar.application.service.tor;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Factory that selects the appropriate {@link TorTextExtractor} strategy for a detected MIME type.
 */
@Component
@RequiredArgsConstructor
public class TorTextExtractorFactory {

    private final List<TorTextExtractor> extractors;

    /** Returns the first extractor strategy that supports the given MIME type. */
    public TorTextExtractor getExtractor(String mimeType) {
        return extractors.stream()
                .filter(extractor -> extractor.supports(mimeType))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unsupported TOR MIME type: " + mimeType));
    }
}
