package egov.scholarship.escholar.application.service;

import egov.scholarship.escholar.application.dto.StudentApplicationDetailResponse;
import egov.scholarship.escholar.application.dto.StudentApplicationStatsResponse;
import egov.scholarship.escholar.application.dto.StudentApplicationSummaryResponse;
import egov.scholarship.escholar.application.model.Application;
import egov.scholarship.escholar.application.model.ApplicationDocument;
import egov.scholarship.escholar.application.model.ApplicationStatus;
import egov.scholarship.escholar.application.repository.ApplicationDocumentRepository;
import egov.scholarship.escholar.application.repository.ApplicationEssayAnswerRepository;
import egov.scholarship.escholar.application.repository.ApplicationRepository;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import egov.scholarship.escholar.shared.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Handles read-only student application queries, stats, details, and document downloads.
 */
@Service
@RequiredArgsConstructor
public class StudentApplicationQueryService {

    private final UserRepository userRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationDocumentRepository applicationDocumentRepository;
    private final ApplicationEssayAnswerRepository essayAnswerRepository;
    private final FileStorageService fileStorageService;

    /** Returns full application details, TOR check results, documents, and essays for the student. */
    @Transactional(readOnly = true)
    public StudentApplicationDetailResponse getMyApplicationDetails(Long applicationId, String studentEmail) {
        User studentUser = resolveStudentUser(studentEmail);

        Application app = applicationRepository.findById(applicationId)
                .filter(a -> a.getDeletedAt() == null
                        && a.getStudent().getUserId().equals(studentUser.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));

        LocalDateTime date = app.getSubmittedAt() != null ? app.getSubmittedAt() : app.getCreatedAt();
        int year = date != null ? date.getYear() : LocalDateTime.now().getYear();
        String ref = String.format("APP-%d-%03d", year, app.getId());

        List<StudentApplicationDetailResponse.DocumentItem> documents = applicationDocumentRepository
                .findActiveByApplicationId(app.getId())
                .stream()
                .map(d -> new StudentApplicationDetailResponse.DocumentItem(
                        d.getId(),
                        d.getDocCategory(),
                        "TOR".equalsIgnoreCase(d.getDocCategory())
                                ? "Transcript of Records (TOR) / Grade Slip"
                                : (d.getRequirement() != null ? d.getRequirement().getLabel() : "Document"),
                        d.getOriginalFilename(),
                        d.getMimeType(),
                        d.getFileSizeBytes(),
                        d.getUploadedAt()
                ))
                .toList();

        List<StudentApplicationDetailResponse.EssayAnswerItem> essays = essayAnswerRepository
                .findByApplicationIdWithPrompt(app.getId())
                .stream()
                .map(e -> new StudentApplicationDetailResponse.EssayAnswerItem(
                        e.getId(),
                        e.getPrompt().getPrompt(),
                        e.getPrompt().getMaxWords(),
                        e.getAnswerText(),
                        e.getWordCount()
                ))
                .toList();

        return new StudentApplicationDetailResponse(
                app.getId(),
                ref,
                app.getScholarship().getId(),
                app.getScholarship().getTitle(),
                app.getScholarship().getDescription(),
                app.getScholarship().getProvider().getOrganizationName(),
                app.getScholarship().getMonthlyAllowance(),
                app.getScholarship().getTuitionSubsidy(),
                app.getScholarship().getBookAllowance(),
                app.getScholarship().getApplicationEnd(),
                app.getStatus(),
                date,
                app.getReviewedAt(),
                app.getReviewRemarks(),
                app.getProviderNotice(),
                app.getProviderNoticeSentAt(),
                app.getScholarContactNumber(),
                app.getScholarContactChannel(),
                app.getScholarContactNotes(),
                app.getScholarContactSubmittedAt(),
                app.getStudent().getContactNo(),
                app.getStudent().getUser().getEmail(),
                app.getStudentGwa(),
                app.getExtractedGwa(),
                app.getExtractedName(),
                app.getExtractedSchool(),
                app.getExtractedCourse(),
                app.getExtractedYearLevel(),
                app.getMatchPriority(),
                app.getGwaCheckStatus(),
                app.getGwaCheckNotes(),
                documents,
                essays
        );
    }

    /** Loads an uploaded document belonging to the student's application. */
    @Transactional(readOnly = true)
    public StudentApplicationService.DocumentDownload loadMyApplicationDocument(
            Long applicationId,
            Long documentId,
            String studentEmail
    ) {
        User studentUser = resolveStudentUser(studentEmail);

        ApplicationDocument doc = applicationDocumentRepository.findById(documentId)
                .filter(d -> d.getDeletedAt() == null
                        && d.getApplication().getId().equals(applicationId)
                        && d.getApplication().getDeletedAt() == null
                        && d.getApplication().getStudent().getUserId().equals(studentUser.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Document not found."));

        Resource resource = fileStorageService.loadAsResource(doc.getFilePath());
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        if (doc.getMimeType() != null && !doc.getMimeType().isBlank()) {
            try {
                mediaType = MediaType.parseMediaType(doc.getMimeType());
            } catch (Exception ignored) {
                // fallback to octet-stream
            }
        }
        return new StudentApplicationService.DocumentDownload(resource, mediaType, doc.getOriginalFilename());
    }

    /** Computes application status counts for the student's My Applications page. */
    @Transactional(readOnly = true)
    public StudentApplicationStatsResponse getMyApplicationStats(String studentEmail) {
        User studentUser = resolveStudentUser(studentEmail);

        List<Application> apps = applicationRepository.findByStudentIdWithScholarship(studentUser.getId());
        long totalSubmitted = 0;
        long underReview = 0;
        long approved = 0;
        long rejected = 0;

        for (Application app : apps) {
            String st = app.getStatus() != null ? app.getStatus().toUpperCase() : "";
            if (ApplicationStatus.DRAFT.name().equals(st)
                    || ApplicationStatus.CANCELLED.name().equals(st)) {
                continue;
            }
            totalSubmitted++;
            switch (st) {
                case "APPROVED" -> approved++;
                case "REJECTED", "CLOSED" -> rejected++;
                default -> underReview++;
            }
        }

        return new StudentApplicationStatsResponse(totalSubmitted, underReview, approved, rejected);
    }

    /** Lists all non-draft applications submitted by the signed-in student. */
    @Transactional(readOnly = true)
    public List<StudentApplicationSummaryResponse> listMyApplications(String studentEmail) {
        User studentUser = resolveStudentUser(studentEmail);
        return listApplicationsByStudentId(studentUser.getId());
    }

    /** Lists all non-draft applications for a given student user ID. */
    @Transactional(readOnly = true)
    public List<StudentApplicationSummaryResponse> listApplicationsByStudentId(Long studentId) {
        return applicationRepository.findByStudentIdWithScholarship(studentId)
                .stream()
                .filter(app -> !"DRAFT".equalsIgnoreCase(app.getStatus()))
                .map(app -> {
                    LocalDateTime date = app.getSubmittedAt() != null ? app.getSubmittedAt() : app.getCreatedAt();
                    int year = date != null ? date.getYear() : LocalDateTime.now().getYear();
                    String ref = String.format("APP-%d-%03d", year, app.getId());
                    return new StudentApplicationSummaryResponse(
                            app.getId(),
                            ref,
                            app.getScholarship().getId(),
                            app.getScholarship().getTitle(),
                            app.getScholarship().getProvider().getOrganizationName(),
                            app.getScholarship().getMonthlyAllowance(),
                            app.getScholarship().getTuitionSubsidy(),
                            date,
                            app.getStatus(),
                            app.getMatchPriority(),
                            app.getGwaCheckStatus(),
                            app.getGwaCheckNotes(),
                            app.getReviewRemarks()
                    );
                })
                .toList();
    }

    private User resolveStudentUser(String studentEmail) {
        return userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));
    }
}
