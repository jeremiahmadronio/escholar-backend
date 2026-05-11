package egov.scholarship.escholar.student.controller;

import egov.scholarship.escholar.shared.dto.ApiResponse;
import egov.scholarship.escholar.student.dto.StudentSummaryResponse;
import egov.scholarship.escholar.student.service.StudentAccountService;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@NullMarked
@RestController
@RequestMapping("/api/admin/students")
@RequiredArgsConstructor
public class AdminStudentController {

    private final StudentAccountService studentAccountService;

    @GetMapping("/table")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Page<StudentSummaryResponse>>> listStudentTable(
            @RequestParam(value = "search", required = false) @Nullable String search,
            @RequestParam(value = "loginMethod", required = false) @Nullable String loginMethod,
            @PageableDefault(size = 6, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(studentAccountService.listStudentTable(search, loginMethod, pageable))
        );
    }
}
