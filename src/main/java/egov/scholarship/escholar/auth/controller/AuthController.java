package egov.scholarship.escholar.auth.controller;

import egov.scholarship.escholar.auth.dto.AuthResponse;
import egov.scholarship.escholar.auth.dto.ForgotPasswordRequest;
import egov.scholarship.escholar.auth.dto.GoogleAuthRequest;
import egov.scholarship.escholar.auth.dto.LoginRequest;
import egov.scholarship.escholar.auth.dto.MfaVerifyRequest;
import egov.scholarship.escholar.auth.dto.RegisterStudentRequest;
import egov.scholarship.escholar.auth.dto.ResetPasswordRequest;
import egov.scholarship.escholar.auth.service.AuthService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Exposes authentication, registration, MFA, Google OAuth, and password reset endpoints. */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /** Checks if an email address is available for registration. */
    @GetMapping("/check-email")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> checkEmail(@RequestParam String email) {
        boolean available = authService.isEmailAvailable(email);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("available", available)));
    }

    /** Registers a new student account and returns session tokens. */
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> registerStudent(
            @Valid @RequestBody RegisterStudentRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthResponse response = authService.registerStudent(request, httpRequest);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Account created. Please complete your profile setup.", response));
    }

    /** Signs in a user with email and password or starts MFA verification. */
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthResponse response = authService.login(request, httpRequest);
        String message = response.mfaRequired()
                ? "Verification code sent to your email."
                : "Signed in successfully.";
        return ResponseEntity.ok(ApiResponse.ok(message, response));
    }

    /** Verifies an MFA code and issues session tokens. */
    @PostMapping("/mfa/verify")
    public ResponseEntity<ApiResponse<AuthResponse>> verifyMfa(
            @Valid @RequestBody MfaVerifyRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthResponse response = authService.verifyMfa(request, httpRequest);
        return ResponseEntity.ok(ApiResponse.ok("MFA verified successfully.", response));
    }

    /** Re-sends an MFA verification code to the user's email. */
    @PostMapping("/mfa/resend")
    public ResponseEntity<ApiResponse<Void>> resendMfa(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.resendMfaCode(request);
        return ResponseEntity.ok(ApiResponse.okMessage("A new verification code has been sent to your email."));
    }

    /** Authenticates or registers a student using a Google ID token. */
    @PostMapping("/google")
    public ResponseEntity<ApiResponse<AuthResponse>> googleAuth(
            @Valid @RequestBody GoogleAuthRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthResponse response = authService.authenticateWithGoogle(request, httpRequest);
        return ResponseEntity.ok(ApiResponse.ok("Signed in with Google.", response));
    }

    /** Sends a password reset code to the user's email. */
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.requestPasswordReset(request);
        return ResponseEntity.ok(ApiResponse.okMessage("Verification code sent to your email."));
    }

    /** Validates a password reset code before setting a new password. */
    @PostMapping("/forgot-password/verify")
    public ResponseEntity<ApiResponse<Void>> verifyResetCode(@Valid @RequestBody MfaVerifyRequest request) {
        authService.verifyPasswordResetCode(request);
        return ResponseEntity.ok(ApiResponse.okMessage("Verification code confirmed."));
    }

    /** Resets the user's password using a verified reset code. */
    @PostMapping("/forgot-password/reset")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.okMessage("Password updated successfully."));
    }

    /** Revokes the provided refresh token to log out. */
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(@RequestBody(required = false) Map<String, String> body) {
        String refreshToken = body != null ? body.get("refreshToken") : null;
        authService.logout(refreshToken);
        return ResponseEntity.ok(ApiResponse.okMessage("Logged out successfully."));
    }

    /** Returns the currently authenticated user's session info. */
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<AuthResponse>> me(Authentication authentication) {
        AuthResponse response = authService.getCurrentUser(authentication.getName());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
