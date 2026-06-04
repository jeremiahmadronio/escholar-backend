package egov.scholarship.escholar.student.controller;

import egov.scholarship.escholar.shared.dto.ApiResponse;
import egov.scholarship.escholar.student.dto.StudentProfileSetupRequest;
import egov.scholarship.escholar.student.dto.StudentProfileSummaryResponse;
import egov.scholarship.escholar.student.service.StudentProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Exposes student profile summary and onboarding setup endpoints. */
@RestController
@RequestMapping("/api/student/profile")
@RequiredArgsConstructor
public class StudentProfileController {

    private final StudentProfileService studentProfileService;

    /** Returns the signed-in student's profile summary. */
    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<StudentProfileSummaryResponse>> getMyProfile(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(studentProfileService.getMyProfileSummary(authentication.getName()))
        );
    }

    /** Saves required student profile fields after registration. */
    @PutMapping("/setup")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> completeSetup(
            Authentication authentication,
            @Valid @RequestBody StudentProfileSetupRequest request
    ) {
        studentProfileService.completeProfileSetup(authentication.getName(), request);
        return ResponseEntity.ok(
                ApiResponse.ok("Student profile setup completed.", Map.of("profileCompleted", true))
        );
    }
}
