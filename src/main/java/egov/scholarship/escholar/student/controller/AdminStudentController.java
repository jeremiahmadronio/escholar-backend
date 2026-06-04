package egov.scholarship.escholar.student.controller;

import egov.scholarship.escholar.application.dto.StudentApplicationSummaryResponse;
import egov.scholarship.escholar.application.service.StudentApplicationService;
import egov.scholarship.escholar.provider.dto.LockProviderRequest;
import egov.scholarship.escholar.shared.audit.dto.AuditLogSummaryResponse;
import egov.scholarship.escholar.shared.audit.service.AuditLogService;
import egov.scholarship.escholar.shared.dto.ApiResponse;
import egov.scholarship.escholar.shared.dto.PageResponse;
import egov.scholarship.escholar.student.dto.StudentDetailResponse;
import egov.scholarship.escholar.student.dto.StudentSummaryResponse;
import egov.scholarship.escholar.student.service.StudentAccountService;
import egov.scholarship.escholar.student.service.StudentAccountStatusService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Exposes student account management, scholarship, activity, and status endpoints for admins. */
@NullMarked
@RestController
@RequestMapping("/api/admin/students")
@RequiredArgsConstructor
public class AdminStudentController {

    private final StudentAccountService studentAccountService;
    private final StudentAccountStatusService studentAccountStatusService;
    private final StudentApplicationService studentApplicationService;
    private final AuditLogService auditLogService;

    /** Returns a paginated table of non-archived student accounts. */
    @GetMapping("/table")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PageResponse<StudentSummaryResponse>>> listStudentTable(
            @RequestParam(value = "search", required = false) @Nullable String search,
            @RequestParam(value = "loginMethod", required = false) @Nullable String loginMethod,
            @PageableDefault(size = 6, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(PageResponse.from(studentAccountService.listStudentTable(search, loginMethod, pageable)))
        );
    }

    /** Returns detailed profile and account information for a student. */
    @GetMapping("/{studentId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<StudentDetailResponse>> getStudent(@PathVariable Long studentId) {
        return ResponseEntity.ok(ApiResponse.ok(studentAccountService.getStudentById(studentId)));
    }

    /** Lists scholarship applications submitted by the given student. */
    @GetMapping("/{studentId}/scholarships")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<StudentApplicationSummaryResponse>>> listStudentScholarships(
            @PathVariable Long studentId
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(studentApplicationService.listApplicationsByStudentId(studentId))
        );
    }

    /** Lists recent audit log activity for the given student. */
    @GetMapping("/{studentId}/activity")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<AuditLogSummaryResponse>>> listStudentActivity(
            @PathVariable Long studentId
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(auditLogService.listUserActivity(studentId))
        );
    }

    /** Locks or unlocks a student account. */
    @PatchMapping("/{studentId}/lock")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> lockStudent(
            @PathVariable Long studentId,
            @Valid @RequestBody(required = false) @Nullable LockProviderRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        studentAccountStatusService.lockStudent(studentId, request, authentication, httpRequest);
        return ResponseEntity.ok(ApiResponse.okMessage("Student account locked."));
    }

    /** Archives a student account. */
    @PatchMapping("/{studentId}/archive")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> archiveStudent(
            @PathVariable Long studentId,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        studentAccountStatusService.archiveStudent(studentId, authentication, httpRequest);
        return ResponseEntity.ok(ApiResponse.okMessage("Student account archived."));
    }

    /** Soft-deletes a student account. */
    @DeleteMapping("/{studentId}/temporary")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> temporaryDeleteStudent(
            @PathVariable Long studentId,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        studentAccountStatusService.temporaryDeleteStudent(studentId, authentication, httpRequest);
        return ResponseEntity.ok(ApiResponse.okMessage("Student account temporarily deleted."));
    }

    /** Permanently deletes a student account. */
    @DeleteMapping("/{studentId}/permanent")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> permanentDeleteStudent(
            @PathVariable Long studentId,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        studentAccountStatusService.permanentDeleteStudent(studentId, authentication, httpRequest);
        return ResponseEntity.ok(ApiResponse.okMessage("Student account permanently deleted."));
    }

    /** Restores an archived or soft-deleted student account. */
    @PatchMapping("/{studentId}/restore")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> restoreStudent(
            @PathVariable Long studentId,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        studentAccountStatusService.restoreStudent(studentId, authentication, httpRequest);
        return ResponseEntity.ok(ApiResponse.okMessage("Student account restored."));
    }
}
