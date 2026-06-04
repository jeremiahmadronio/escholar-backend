package egov.scholarship.escholar.auth.service;

import egov.scholarship.escholar.auth.dto.ForgotPasswordRequest;
import egov.scholarship.escholar.auth.dto.MfaVerifyRequest;
import egov.scholarship.escholar.auth.dto.ResetPasswordRequest;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserCredential;
import egov.scholarship.escholar.auth.repository.UserCredentialRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.auth.service.mfa.MfaProviderFactory;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Handles password-reset OTP issuance, verification, and credential updates.
 */
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final PasswordEncoder passwordEncoder;
    private final MfaProviderFactory mfaProviderFactory;
    private final AuthTokenAndValidationService tokenAndValidationService;

    /** Sends a password reset OTP if the account is active and uses password login. */
    @Transactional
    public void requestPasswordReset(ForgotPasswordRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new BadRequestException("No active account found with that email address."));

        tokenAndValidationService.validateAccountActive(user);

        if (userCredentialRepository.findById(user.getId()).isEmpty()) {
            throw new BadRequestException("This account uses Google Sign-In and does not have a password.");
        }

        mfaProviderFactory.getDefaultProvider().sendPasswordResetCode(normalizedEmail);
    }

    /** Checks whether the submitted password reset code is valid. */
    public void verifyPasswordResetCode(MfaVerifyRequest request) {
        mfaProviderFactory.getDefaultProvider().checkPasswordResetCode(request.email(), request.code());
    }

    /** Consumes the reset code and saves the user's new password. */
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        mfaProviderFactory.getDefaultProvider().consumePasswordResetCode(normalizedEmail, request.code());

        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(normalizedEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new BadRequestException("Account not found."));

        tokenAndValidationService.validateAccountActive(user);

        UserCredential credential = userCredentialRepository.findById(user.getId())
                .orElseThrow(() -> new BadRequestException("Password credentials not found for this account."));

        if (passwordEncoder.matches(request.newPassword(), credential.getPasswordHash())) {
            throw new BadRequestException("New password must be different from your current password.");
        }

        credential.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        credential.setPasswordChangedAt(LocalDateTime.now());
        credential.setMustChangePassword(false);
        userCredentialRepository.save(credential);
    }
}
