package egov.scholarship.escholar.auth.service.mfa;

/**
 * Strategy interface for sending and verifying MFA and password-reset verification codes.
 */
public interface MfaProvider {

    MfaChannel getChannel();

    void sendMfaCode(String recipient);

    void verifyMfaCode(String recipient, String code);

    void sendPasswordResetCode(String recipient);

    void checkPasswordResetCode(String recipient, String code);

    void consumePasswordResetCode(String recipient, String code);
}
