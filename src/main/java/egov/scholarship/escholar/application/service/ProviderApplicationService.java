package egov.scholarship.escholar.application.service;

import egov.scholarship.escholar.application.dto.ApplicationMessageResponse;
import egov.scholarship.escholar.application.dto.ProviderApplicationDecisionRequest;
import egov.scholarship.escholar.application.dto.ProviderApplicationDetailResponse;
import egov.scholarship.escholar.application.dto.ProviderApplicationStatsResponse;
import egov.scholarship.escholar.application.dto.ProviderApplicationSummaryResponse;
import egov.scholarship.escholar.application.dto.ProviderScholarNoticeRequest;
import egov.scholarship.escholar.application.dto.ProviderScholarResponse;
import egov.scholarship.escholar.application.dto.SendApplicationMessageRequest;
import egov.scholarship.escholar.application.dto.StudentApplicationDetailResponse;
import egov.scholarship.escholar.application.model.Application;
import egov.scholarship.escholar.application.model.ApplicationDocument;
import egov.scholarship.escholar.application.model.ApplicationMessage;
import egov.scholarship.escholar.application.model.ApplicationStatus;
import egov.scholarship.escholar.application.repository.ApplicationDocumentRepository;
import egov.scholarship.escholar.application.repository.ApplicationEssayAnswerRepository;
import egov.scholarship.escholar.application.repository.ApplicationMessageRepository;
import egov.scholarship.escholar.application.repository.ApplicationRepository;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import egov.scholarship.escholar.shared.storage.FileStorageService;
import egov.scholarship.escholar.student.model.StudentProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Handles provider-side application review, coordination notices, and scholar messaging. */
@Service
@RequiredArgsConstructor
public class ProviderApplicationService {

    private final ApplicationRepository applicationRepository;
    private final ApplicationDocumentRepository applicationDocumentRepository;
    private final ApplicationEssayAnswerRepository essayAnswerRepository;
    private final ApplicationMessageRepository applicationMessageRepository;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;

    /** Computes applicant pipeline counts and full-match totals for the provider. */
    @Transactional(readOnly = true)
    public ProviderApplicationStatsResponse getPipelineStats(String providerEmail) {
        User providerUser = findProviderUser(providerEmail);
        List<Application> applications = applicationRepository.findByProviderIdWithDetails(providerUser.getId());

        long totalApplicants = applications.size();
        long underReview = 0;
        long approved = 0;
        long rejected = 0;

        for (Application app : applications) {
            String status = app.getStatus() != null ? app.getStatus().toUpperCase(Locale.ROOT) : "";
            switch (status) {
                case "APPROVED" -> approved++;
                case "REJECTED", "CLOSED" -> rejected++;
                default -> underReview++;
            }
        }

        return new ProviderApplicationStatsResponse(totalApplicants, underReview, approved, rejected);
    }

    /** Lists submitted applications for the provider, prioritizing full-match entries. */
    @Transactional(readOnly = true)
    public List<ProviderApplicationSummaryResponse> listPipelineApplications(String providerEmail) {
        User providerUser = findProviderUser(providerEmail);
        return applicationRepository.findByProviderIdWithDetails(providerUser.getId())
                .stream()
                .map(this::toSummaryResponse)
                .toList();
    }

    /** Returns full application, TOR verification, document, and essay details for review. */
    @Transactional(readOnly = true)
    public ProviderApplicationDetailResponse getApplicationDetails(Long applicationId, String providerEmail) {
        User providerUser = findProviderUser(providerEmail);
        Application app = applicationRepository.findByIdForProvider(applicationId, providerUser.getId())
                .filter(a -> !"DRAFT".equalsIgnoreCase(a.getStatus()))
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));

        StudentProfile student = app.getStudent();
        LocalDateTime date = app.getSubmittedAt() != null ? app.getSubmittedAt() : app.getCreatedAt();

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

        return new ProviderApplicationDetailResponse(
                app.getId(),
                formatReferenceCode(app.getId(), date),
                app.getScholarship().getId(),
                app.getScholarship().getTitle(),
                student.getUserId(),
                formatStudentName(student),
                student.getUser().getEmail(),
                student.getSchool(),
                student.getCourse(),
                student.getYearLevel(),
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
                student.getContactNo(),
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

    /** Loads a submitted application document owned by the provider's scholarship. */
    @Transactional(readOnly = true)
    public StudentApplicationService.DocumentDownload loadApplicationDocument(
            Long applicationId,
            Long documentId,
            String providerEmail
    ) {
        User providerUser = findProviderUser(providerEmail);
        ApplicationDocument doc = applicationDocumentRepository.findById(documentId)
                .filter(d -> d.getDeletedAt() == null
                        && d.getApplication().getId().equals(applicationId)
                        && d.getApplication().getDeletedAt() == null
                        && d.getApplication().getScholarship().getDeletedAt() == null
                        && d.getApplication().getScholarship().getProvider().getUserId().equals(providerUser.getId()))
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

    /** Approves or rejects an application while enforcing available scholarship slots. */
    @Transactional
    public ProviderApplicationSummaryResponse decideApplication(
            Long applicationId,
            String providerEmail,
            ProviderApplicationDecisionRequest request
    ) {
        User providerUser = findProviderUser(providerEmail);
        Application app = applicationRepository.findByIdForProvider(applicationId, providerUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));

        String currentStatus = app.getStatus() != null ? app.getStatus().toUpperCase(Locale.ROOT) : "";
        if (ApplicationStatus.DRAFT.name().equals(currentStatus)
                || ApplicationStatus.CANCELLED.name().equals(currentStatus)) {
            throw new BadRequestException("This application cannot be reviewed.");
        }

        String targetStatus = request.status().trim().toUpperCase(Locale.ROOT);
        if (!ApplicationStatus.APPROVED.name().equals(targetStatus)
                && !ApplicationStatus.REJECTED.name().equals(targetStatus)) {
            throw new BadRequestException("Decision status must be APPROVED or REJECTED.");
        }

        if (ApplicationStatus.APPROVED.name().equals(targetStatus)
                && !ApplicationStatus.APPROVED.name().equals(currentStatus)) {
            Integer slots = app.getScholarship().getSlotsAvailable();
            if (slots != null && slots > 0) {
                long approvedCount = countApprovedForScholarship(app.getScholarship().getId());
                if (approvedCount >= slots) {
                    throw new BadRequestException("All available slots for this scholarship are already filled.");
                }
            }
        }

        app.setStatus(targetStatus);
        app.setReviewedBy(providerUser);
        app.setReviewedAt(LocalDateTime.now());
        app.setReviewRemarks(
                request.reviewRemarks() != null && !request.reviewRemarks().isBlank()
                        ? request.reviewRemarks().trim()
                        : null
        );

        Application saved = applicationRepository.save(app);
        return toSummaryResponse(saved);
    }

    /** Lists approved scholars and their grant coordination status for the provider. */
    @Transactional(readOnly = true)
    public List<ProviderScholarResponse> listActiveScholars(String providerEmail) {
        User providerUser = findProviderUser(providerEmail);
        return applicationRepository.findByProviderIdWithDetails(providerUser.getId())
                .stream()
                .filter(app -> ApplicationStatus.APPROVED.name().equalsIgnoreCase(app.getStatus()))
                .map(this::toScholarResponse)
                .toList();
    }

    /** Sends or updates a grant coordination notice for an approved scholar. */
    @Transactional
    public ProviderScholarResponse sendScholarNotice(
            Long applicationId,
            String providerEmail,
            ProviderScholarNoticeRequest request
    ) {
        User providerUser = findProviderUser(providerEmail);
        Application app = applicationRepository.findByIdForProvider(applicationId, providerUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));

        if (!ApplicationStatus.APPROVED.name().equalsIgnoreCase(app.getStatus())) {
            throw new BadRequestException("Coordination notices can only be sent to approved scholars.");
        }

        app.setProviderNotice(request.message().trim());
        app.setProviderNoticeSentAt(LocalDateTime.now());
        Application saved = applicationRepository.save(app);
        return toScholarResponse(saved);
    }

    private ProviderScholarResponse toScholarResponse(Application app) {
        StudentProfile student = app.getStudent();
        LocalDateTime date = app.getSubmittedAt() != null ? app.getSubmittedAt() : app.getCreatedAt();
        return new ProviderScholarResponse(
                app.getId(),
                formatReferenceCode(app.getId(), date),
                app.getScholarship().getId(),
                app.getScholarship().getTitle(),
                student.getUserId(),
                formatStudentName(student),
                student.getUser().getEmail(),
                student.getContactNo(),
                student.getSchool(),
                student.getCourse(),
                student.getYearLevel(),
                app.getScholarship().getMonthlyAllowance(),
                app.getScholarship().getTuitionSubsidy(),
                app.getReviewedAt(),
                app.getProviderNotice(),
                app.getProviderNoticeSentAt(),
                app.getScholarContactNumber(),
                app.getScholarContactChannel(),
                app.getScholarContactNotes(),
                app.getScholarContactSubmittedAt()
        );
    }

    /** Lists grant coordination messages exchanged with an approved scholar. */
    @Transactional(readOnly = true)
    public List<ApplicationMessageResponse> listMessages(Long applicationId, String providerEmail) {
        User providerUser = findProviderUser(providerEmail);
        Application app = applicationRepository.findByIdForProvider(applicationId, providerUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));

        if (!ApplicationStatus.APPROVED.name().equalsIgnoreCase(app.getStatus())) {
            throw new BadRequestException("Messaging is only available for approved scholars.");
        }

        return applicationMessageRepository.findByApplicationIdOrderByCreatedAtAsc(app.getId())
                .stream()
                .map(m -> toMessageResponse(m, app))
                .toList();
    }

    /** Sends a grant coordination message from the provider to an approved scholar. */
    @Transactional
    public ApplicationMessageResponse sendMessage(
            Long applicationId,
            String providerEmail,
            SendApplicationMessageRequest request
    ) {
        User providerUser = findProviderUser(providerEmail);
        Application app = applicationRepository.findByIdForProvider(applicationId, providerUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));

        if (!ApplicationStatus.APPROVED.name().equalsIgnoreCase(app.getStatus())) {
            throw new BadRequestException("Messaging is only available for approved scholars.");
        }

        ApplicationMessage message = new ApplicationMessage();
        message.setApplication(app);
        message.setSender(providerUser);
        message.setSenderRole("PROVIDER");
        message.setMessageText(request.messageText().trim());
        ApplicationMessage saved = applicationMessageRepository.save(message);
        return toMessageResponse(saved, app);
    }

    private ApplicationMessageResponse toMessageResponse(ApplicationMessage m, Application app) {
        boolean isProvider = "PROVIDER".equalsIgnoreCase(m.getSenderRole());
        String senderName = isProvider
                ? app.getScholarship().getProvider().getOrganizationName()
                : formatStudentName(app.getStudent());
        String senderAvatarUrl = resolveAvatarUrl(isProvider, app);
        return new ApplicationMessageResponse(
                m.getId(),
                m.getSender().getId(),
                m.getSenderRole(),
                senderName,
                senderAvatarUrl,
                m.getMessageText(),
                m.getCreatedAt()
        );
    }

    private String resolveAvatarUrl(boolean isProvider, Application app) {
        if (isProvider) {
            var provider = app.getScholarship().getProvider();
            String logo = provider.getLogoUrl();
            if (logo == null || logo.isBlank()) {
                return null;
            }
            return logo.startsWith("http") ? logo : "/api/provider/settings/logo/" + provider.getUserId();
        }
        var student = app.getStudent();
        String photo = student.getPhotoUrl();
        if (photo == null || photo.isBlank()) {
            return null;
        }
        return photo.startsWith("http") ? photo : "/api/student/settings/photo/" + student.getUserId();
    }

    private long countApprovedForScholarship(Long scholarshipId) {
        List<Object[]> rows = applicationRepository.countApprovedSlotsByScholarshipIds(List.of(scholarshipId));
        if (rows.isEmpty()) {
            return 0L;
        }
        Object countObj = rows.getFirst()[1];
        return countObj instanceof Number num ? num.longValue() : 0L;
    }

    private User findProviderUser(String providerEmail) {
        return userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(providerEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Provider user not found."));
    }

    private ProviderApplicationSummaryResponse toSummaryResponse(Application app) {
        StudentProfile student = app.getStudent();
        LocalDateTime date = app.getSubmittedAt() != null ? app.getSubmittedAt() : app.getCreatedAt();
        return new ProviderApplicationSummaryResponse(
                app.getId(),
                formatReferenceCode(app.getId(), date),
                app.getScholarship().getId(),
                app.getScholarship().getTitle(),
                student.getUserId(),
                formatStudentName(student),
                student.getUser().getEmail(),
                student.getSchool(),
                student.getCourse(),
                student.getYearLevel(),
                app.getStudentGwa(),
                app.getExtractedGwa(),
                date,
                app.getStatus(),
                app.getMatchPriority(),
                app.getGwaCheckStatus(),
                app.getGwaCheckNotes()
        );
    }

    private String formatReferenceCode(Long id, LocalDateTime date) {
        int year = date != null ? date.getYear() : LocalDateTime.now().getYear();
        return String.format("APP-%d-%03d", year, id);
    }

    private String formatStudentName(StudentProfile student) {
        return List.of(
                        Objects.toString(student.getFirstName(), "").trim(),
                        Objects.toString(student.getMiddleName(), "").trim(),
                        Objects.toString(student.getLastName(), "").trim(),
                        Objects.toString(student.getSuffix(), "").trim()
                )
                .stream()
                .filter(part -> !part.isEmpty())
                .reduce((a, b) -> a + " " + b)
                .orElse("Student");
    }
}
