package egov.scholarship.escholar.application.controller;

import egov.scholarship.escholar.application.dto.ApplicationMessageResponse;
import egov.scholarship.escholar.application.dto.SendApplicationMessageRequest;
import egov.scholarship.escholar.application.dto.StudentApplicationDetailResponse;
import egov.scholarship.escholar.application.dto.StudentApplicationStatsResponse;
import egov.scholarship.escholar.application.dto.StudentApplicationSubmitResponse;
import egov.scholarship.escholar.application.dto.StudentApplicationSummaryResponse;
import egov.scholarship.escholar.application.dto.StudentContactInfoRequest;
import egov.scholarship.escholar.application.dto.TorVerificationResponse;
import egov.scholarship.escholar.application.service.StudentApplicationService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** Exposes application submission, TOR verification, tracking, and coordination endpoints for students. */
@RestController
@RequestMapping("/api/student/applications")
@PreAuthorize("hasRole('STUDENT')")
@RequiredArgsConstructor
public class StudentApplicationController {

    private final StudentApplicationService studentApplicationService;

    /** Returns application status counts for the signed-in student. */
    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<StudentApplicationStatsResponse>> getMyApplicationStats(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(studentApplicationService.getMyApplicationStats(authentication.getName()))
        );
    }

    /** Lists applications submitted by the signed-in student. */
    @GetMapping
    public ResponseEntity<ApiResponse<List<StudentApplicationSummaryResponse>>> listMyApplications(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(studentApplicationService.listMyApplications(authentication.getName()))
        );
    }

    /** Returns full details of a student's application. */
    @GetMapping("/{applicationId}")
    public ResponseEntity<ApiResponse<StudentApplicationDetailResponse>> getMyApplicationDetails(
            @PathVariable Long applicationId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        studentApplicationService.getMyApplicationDetails(applicationId, authentication.getName())
                )
        );
    }

    /** Downloads an uploaded document from the student's application. */
    @GetMapping("/{applicationId}/documents/{documentId}")
    public ResponseEntity<Resource> downloadMyApplicationDocument(
            @PathVariable Long applicationId,
            @PathVariable Long documentId,
            Authentication authentication
    ) {
        StudentApplicationService.DocumentDownload download = studentApplicationService.loadMyApplicationDocument(
                applicationId,
                documentId,
                authentication.getName()
        );
        return ResponseEntity.ok()
                .contentType(download.mediaType())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"" + download.filename().replace("\"", "") + "\""
                )
                .body(download.resource());
    }

    /** Cancels a pending application owned by the signed-in student. */
    @PatchMapping("/{applicationId}/cancel")
    public ResponseEntity<ApiResponse<Void>> cancelApplication(
            @PathVariable Long applicationId,
            Authentication authentication
    ) {
        studentApplicationService.cancelMyApplication(applicationId, authentication.getName());
        return ResponseEntity.ok(ApiResponse.okMessage("Application cancelled."));
    }

    /** Submits grant claiming contact details for an approved application. */
    @PatchMapping("/{applicationId}/contact-info")
    public ResponseEntity<ApiResponse<Void>> submitContactInfo(
            @PathVariable Long applicationId,
            @Valid @RequestBody StudentContactInfoRequest request,
            Authentication authentication
    ) {
        studentApplicationService.submitContactInfo(applicationId, authentication.getName(), request);
        return ResponseEntity.ok(ApiResponse.okMessage("Contact information submitted to provider."));
    }

    /** Lists grant coordination messages for an approved application. */
    @GetMapping("/{applicationId}/messages")
    public ResponseEntity<ApiResponse<List<ApplicationMessageResponse>>> listMessages(
            @PathVariable Long applicationId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(studentApplicationService.listMessages(applicationId, authentication.getName()))
        );
    }

    /** Sends a grant coordination message to the scholarship provider. */
    @PostMapping("/{applicationId}/messages")
    public ResponseEntity<ApiResponse<ApplicationMessageResponse>> sendMessage(
            @PathVariable Long applicationId,
            @Valid @RequestBody SendApplicationMessageRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "Message sent.",
                        studentApplicationService.sendMessage(applicationId, authentication.getName(), request)
                )
        );
    }

    /** Runs TOR extraction and profile matching before application submission. */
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

    /** Submits a scholarship application with uploaded documents and essay answers. */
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
