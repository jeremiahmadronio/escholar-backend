package egov.scholarship.escholar.application.controller;

import egov.scholarship.escholar.application.dto.StudentApplicationSubmitResponse;
import egov.scholarship.escholar.application.dto.TorVerificationResponse;
import egov.scholarship.escholar.application.service.StudentApplicationService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/student/applications")
@PreAuthorize("hasRole('STUDENT')")
@RequiredArgsConstructor
public class StudentApplicationController {

    private final StudentApplicationService studentApplicationService;

    @PostMapping(value = "/{scholarshipId}/verify-tor", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<TorVerificationResponse>> verifyTor(
            @PathVariable Long scholarshipId,
            @RequestPart("torFile") MultipartFile torFile,
            Authentication authentication
    ) {
        TorVerificationResponse response = studentApplicationService.verifyTor(
                scholarshipId,
                authentication.getName(),
                torFile
        );
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping(value = "/{scholarshipId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<StudentApplicationSubmitResponse>> submitApplication(
            @PathVariable Long scholarshipId,
            @RequestPart("torFile") MultipartFile torFile,
            @RequestParam(value = "requirementIds", required = false) List<Long> requirementIds,
            @RequestPart(value = "files", required = false) List<MultipartFile> files,
            @RequestParam(value = "essays", required = false) String essaysJson,
            Authentication authentication
    ) {
        StudentApplicationSubmitResponse response = studentApplicationService.submitApplication(
                scholarshipId,
                authentication.getName(),
                torFile,
                requirementIds,
                files,
                essaysJson
        );
        return ResponseEntity.ok(ApiResponse.ok("Application submitted successfully.", response));
    }
}
