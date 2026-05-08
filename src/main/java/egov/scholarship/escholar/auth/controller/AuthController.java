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

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @GetMapping("/check-email")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> checkEmail(@RequestParam String email) {
        boolean available = authService.isEmailAvailable(email);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("available", available)));
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> registerStudent(
            @Valid @RequestBody RegisterStudentRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthResponse response = authService.registerStudent(request, httpRequest);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Account created. Please complete your profile setup.", response));
    }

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

    @PostMapping("/mfa/verify")
    public ResponseEntity<ApiResponse<AuthResponse>> verifyMfa(
            @Valid @RequestBody MfaVerifyRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthResponse response = authService.verifyMfa(request, httpRequest);
        return ResponseEntity.ok(ApiResponse.ok("MFA verified successfully.", response));
    }

    @PostMapping("/mfa/resend")
    public ResponseEntity<ApiResponse<Void>> resendMfa(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.resendMfaCode(request);
        return ResponseEntity.ok(ApiResponse.okMessage("A new verification code has been sent to your email."));
    }

    @PostMapping("/google")
    public ResponseEntity<ApiResponse<AuthResponse>> googleAuth(
            @Valid @RequestBody GoogleAuthRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthResponse response = authService.authenticateWithGoogle(request, httpRequest);
        return ResponseEntity.ok(ApiResponse.ok("Signed in with Google.", response));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.requestPasswordReset(request);
        return ResponseEntity.ok(ApiResponse.okMessage("Verification code sent to your email."));
    }

    @PostMapping("/forgot-password/verify")
    public ResponseEntity<ApiResponse<Void>> verifyResetCode(@Valid @RequestBody MfaVerifyRequest request) {
        authService.verifyPasswordResetCode(request);
        return ResponseEntity.ok(ApiResponse.okMessage("Verification code confirmed."));
    }

    @PostMapping("/forgot-password/reset")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.okMessage("Password updated successfully."));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(@RequestBody(required = false) Map<String, String> body) {
        String refreshToken = body != null ? body.get("refreshToken") : null;
        authService.logout(refreshToken);
        return ResponseEntity.ok(ApiResponse.okMessage("Logged out successfully."));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<AuthResponse>> me(Authentication authentication) {
        AuthResponse response = authService.getCurrentUser(authentication.getName());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
