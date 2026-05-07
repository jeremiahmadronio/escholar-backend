package egov.scholarship.escholar.shared.security;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
@Converter
@RequiredArgsConstructor
public class AesLocalDateConverter implements AttributeConverter<LocalDate, String> {

    private final AesEncryptionService aesEncryptionService;

    @Override
    public String convertToDatabaseColumn(LocalDate attribute) {
        if (attribute == null) {
            return null;
        }
        return aesEncryptionService.encrypt(attribute.toString());
    }

    @Override
    public LocalDate convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return null;
        }
        return LocalDate.parse(aesEncryptionService.decrypt(dbData));
    }
}
