package egov.scholarship.escholar.auth.service;

import egov.scholarship.escholar.auth.service.mfa.MfaChannel;
import egov.scholarship.escholar.auth.service.mfa.MfaProvider;
import egov.scholarship.escholar.shared.exception.UnauthorizedException;
import egov.scholarship.escholar.shared.mail.AsyncMailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Sends and verifies time-limited OTP codes over email for MFA and password resets. */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailMfaService implements MfaProvider {

    /** Identifies this provider as the email OTP channel. */
    @Override
    public MfaChannel getChannel() {
        return MfaChannel.EMAIL;
    }

    private static final long OTP_TTL_SECONDS = 300; // 5 minutes
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AsyncMailService asyncMailService;

    private final Map<String, OtpRecord> otpStore = new ConcurrentHashMap<>();
    private final Map<String, OtpRecord> resetOtpStore = new ConcurrentHashMap<>();

    /** Generates and emails a 6-digit MFA code valid for 5 minutes. */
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

    /** Verifies and consumes the active MFA code for the given email. */
    public void verifyMfaCode(String email, String code) {
        verifyFromStore(otpStore, email, code, true);
    }

    /** Generates and emails a 6-digit password reset code valid for 5 minutes. */
    public void sendPasswordResetCode(String recipientEmail) {
        String normalizedEmail = recipientEmail.trim().toLowerCase();
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        resetOtpStore.put(normalizedEmail, new OtpRecord(code, Instant.now().plusSeconds(OTP_TTL_SECONDS)));

        asyncMailService.sendTextEmail(
                normalizedEmail,
                "eScholar Password Reset Code",
                "Your eScholar password reset verification code is: " + code + "\n\n" +
                        "This code will expire in 5 minutes. If you did not request a password reset, please ignore this email."
        );
    }

    /** Validates the password reset code without removing it from the store. */
    public void checkPasswordResetCode(String email, String code) {
        verifyFromStore(resetOtpStore, email, code, false);
    }

    /** Validates and consumes the password reset code for the given email. */
    public void consumePasswordResetCode(String email, String code) {
        verifyFromStore(resetOtpStore, email, code, true);
    }

    private void verifyFromStore(Map<String, OtpRecord> store, String email, String code, boolean consume) {
        String normalizedEmail = email.trim().toLowerCase();
        OtpRecord record = store.get(normalizedEmail);

        if (record == null) {
            throw new UnauthorizedException("No active verification code found. Please request a new code.");
        }
        if (Instant.now().isAfter(record.expiresAt())) {
            store.remove(normalizedEmail);
            throw new UnauthorizedException("Verification code has expired. Please request a new code.");
        }
        if (!record.code().equals(code.trim())) {
            throw new UnauthorizedException("Invalid verification code. Please try again.");
        }

        if (consume) {
            store.remove(normalizedEmail);
        }
    }

    private record OtpRecord(String code, Instant expiresAt) {
    }
}
