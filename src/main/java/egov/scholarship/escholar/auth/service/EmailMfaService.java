package egov.scholarship.escholar.auth.service;

import egov.scholarship.escholar.shared.exception.UnauthorizedException;
import egov.scholarship.escholar.shared.mail.AsyncMailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailMfaService {

    private static final long OTP_TTL_SECONDS = 300; // 5 minutes
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AsyncMailService asyncMailService;

    private final Map<String, OtpRecord> otpStore = new ConcurrentHashMap<>();

    public void sendMfaCode(String recipientEmail) {
        String normalizedEmail = recipientEmail.trim().toLowerCase();
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        otpStore.put(normalizedEmail, new OtpRecord(code, Instant.now().plusSeconds(OTP_TTL_SECONDS)));

        asyncMailService.sendTextEmail(
                normalizedEmail,
                "eScholar Verification Code",
                "Your eScholar MFA verification code is: " + code + "\n\n" +
                        "This code will expire in 5 minutes. If you did not request this login, please ignore this email."
        );
    }

    public void verifyMfaCode(String email, String code) {
        String normalizedEmail = email.trim().toLowerCase();
        OtpRecord record = otpStore.get(normalizedEmail);

        if (record == null) {
            throw new UnauthorizedException("No active verification code found. Please sign in again.");
        }
        if (Instant.now().isAfter(record.expiresAt())) {
            otpStore.remove(normalizedEmail);
            throw new UnauthorizedException("Verification code has expired. Please sign in again.");
        }
        if (!record.code().equals(code.trim())) {
            throw new UnauthorizedException("Invalid verification code.");
        }

        otpStore.remove(normalizedEmail);
    }

    private record OtpRecord(String code, Instant expiresAt) {
    }
}
