package egov.scholarship.escholar.scholarship.controller;

import egov.scholarship.escholar.scholarship.dto.StudentScholarshipDetailResponse;
import egov.scholarship.escholar.scholarship.dto.StudentScholarshipSummaryResponse;
import egov.scholarship.escholar.scholarship.service.StudentScholarshipService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Exposes scholarship browsing, details, and bookmark endpoints for students. */
@RestController
@RequestMapping("/api/student/scholarships")
@PreAuthorize("hasRole('STUDENT')")
@RequiredArgsConstructor
public class StudentScholarshipController {

    private final StudentScholarshipService studentScholarshipService;

    /** Lists active published scholarships with match scores for the student. */
    @GetMapping
    public ResponseEntity<ApiResponse<List<StudentScholarshipSummaryResponse>>> browseScholarships(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(studentScholarshipService.browseScholarships(authentication.getName()))
        );
    }

    /** Lists scholarships bookmarked by the signed-in student. */
    @GetMapping("/saved")
    public ResponseEntity<ApiResponse<List<StudentScholarshipSummaryResponse>>> listSavedScholarships(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(studentScholarshipService.listSavedScholarships(authentication.getName()))
        );
    }

    /** Returns full scholarship details and match breakdown for the student. */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<StudentScholarshipDetailResponse>> getScholarshipDetails(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(studentScholarshipService.getScholarshipDetails(id, authentication.getName()))
        );
    }

    /** Bookmarks a scholarship for the signed-in student. */
    @PostMapping("/{id}/save")
    public ResponseEntity<ApiResponse<Void>> saveScholarship(
            @PathVariable Long id,
            Authentication authentication
    ) {
        studentScholarshipService.saveScholarship(id, authentication.getName());
        return ResponseEntity.ok(ApiResponse.okMessage("Scholarship saved."));
    }

    /** Removes a scholarship from the signed-in student's bookmarks. */
    @DeleteMapping("/{id}/save")
    public ResponseEntity<ApiResponse<Void>> unsaveScholarship(
            @PathVariable Long id,
            Authentication authentication
    ) {
        studentScholarshipService.unsaveScholarship(id, authentication.getName());
        return ResponseEntity.ok(ApiResponse.okMessage("Scholarship removed from saved."));
    }
}
