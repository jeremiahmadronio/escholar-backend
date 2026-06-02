package egov.scholarship.escholar.application.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import egov.scholarship.escholar.application.dto.ApplicationMessageResponse;
import egov.scholarship.escholar.application.dto.SendApplicationMessageRequest;
import egov.scholarship.escholar.application.dto.StudentApplicationDetailResponse;
import egov.scholarship.escholar.application.dto.StudentApplicationStatsResponse;
import egov.scholarship.escholar.application.dto.StudentApplicationSubmitResponse;
import egov.scholarship.escholar.application.dto.StudentApplicationSummaryResponse;
import egov.scholarship.escholar.application.dto.StudentContactInfoRequest;
import egov.scholarship.escholar.application.dto.TorVerificationResponse;
import egov.scholarship.escholar.application.model.Application;
import egov.scholarship.escholar.application.model.ApplicationDocument;
import egov.scholarship.escholar.application.model.ApplicationEssayAnswer;
import egov.scholarship.escholar.application.model.ApplicationMessage;
import egov.scholarship.escholar.application.model.ApplicationStatus;
import egov.scholarship.escholar.application.repository.ApplicationDocumentRepository;
import egov.scholarship.escholar.application.repository.ApplicationEssayAnswerRepository;
import egov.scholarship.escholar.application.repository.ApplicationMessageRepository;
import egov.scholarship.escholar.application.repository.ApplicationRepository;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.scholarship.model.Scholarship;
import egov.scholarship.escholar.scholarship.model.ScholarshipEssayPrompt;
import egov.scholarship.escholar.scholarship.model.ScholarshipRequirement;
import egov.scholarship.escholar.scholarship.repository.ScholarshipEssayPromptRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipRepository;
import egov.scholarship.escholar.scholarship.repository.ScholarshipRequirementRepository;
import egov.scholarship.escholar.scholarship.service.StudentScholarshipService;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import egov.scholarship.escholar.shared.storage.FileStorageService;
import egov.scholarship.escholar.shared.storage.FileTypeValidationService;
import egov.scholarship.escholar.student.model.StudentProfile;
import egov.scholarship.escholar.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class StudentApplicationService {

    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final ScholarshipRepository scholarshipRepository;
    private final ScholarshipRequirementRepository requirementRepository;
    private final ScholarshipEssayPromptRepository essayPromptRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationDocumentRepository applicationDocumentRepository;
    private final ApplicationEssayAnswerRepository essayAnswerRepository;
    private final ApplicationMessageRepository applicationMessageRepository;
    private final StudentScholarshipService studentScholarshipService;
    private final FileStorageService fileStorageService;
    private final FileTypeValidationService fileTypeValidationService;
    private final TorVerificationService torVerificationService;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    public record EssayAnswerInput(Long promptId, String answerText) {
    }

    @Transactional(readOnly = true)
    public StudentApplicationDetailResponse getMyApplicationDetails(Long applicationId, String studentEmail) {
        User studentUser = userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));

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

    @Transactional(readOnly = true)
    public DocumentDownload loadMyApplicationDocument(
            Long applicationId,
            Long documentId,
            String studentEmail
    ) {
        User studentUser = userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));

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
        return new DocumentDownload(resource, mediaType, doc.getOriginalFilename());
    }

    public record DocumentDownload(Resource resource, MediaType mediaType, String filename) {
    }

    @Transactional(readOnly = true)
    public StudentApplicationStatsResponse getMyApplicationStats(String studentEmail) {
        User studentUser = userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));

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

    @Transactional(readOnly = true)
    public List<StudentApplicationSummaryResponse> listMyApplications(String studentEmail) {
        User studentUser = userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));

        return listApplicationsByStudentId(studentUser.getId());
    }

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

    @Transactional
    public void cancelMyApplication(Long applicationId, String studentEmail) {
        User studentUser = userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));

        Application application = applicationRepository.findById(applicationId)
                .filter(app -> app.getDeletedAt() == null
                        && app.getStudent().getUserId().equals(studentUser.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));

        String currentStatus = application.getStatus() != null
                ? application.getStatus().toUpperCase()
                : "";
        if (ApplicationStatus.APPROVED.name().equals(currentStatus)
                || ApplicationStatus.REJECTED.name().equals(currentStatus)
                || ApplicationStatus.CLOSED.name().equals(currentStatus)
                || ApplicationStatus.CANCELLED.name().equals(currentStatus)) {
            throw new BadRequestException("This application can no longer be cancelled.");
        }

        application.setStatus(ApplicationStatus.CANCELLED.name());
        applicationRepository.save(application);
    }

    @Transactional
    public void submitContactInfo(
            Long applicationId,
            String studentEmail,
            StudentContactInfoRequest request
    ) {
        User studentUser = userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));

        Application application = applicationRepository.findById(applicationId)
                .filter(app -> app.getDeletedAt() == null
                        && app.getStudent().getUserId().equals(studentUser.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));

        if (!ApplicationStatus.APPROVED.name().equalsIgnoreCase(application.getStatus())) {
            throw new BadRequestException("Contact details can only be submitted for approved applications.");
        }

        application.setScholarContactNumber(request.contactNumber().trim());
        application.setScholarContactChannel(
                request.preferredChannel() != null && !request.preferredChannel().isBlank()
                        ? request.preferredChannel().trim()
                        : null
        );
        application.setScholarContactNotes(
                request.notes() != null && !request.notes().isBlank()
                        ? request.notes().trim()
                        : null
        );
        application.setScholarContactSubmittedAt(LocalDateTime.now());
        applicationRepository.save(application);
    }

    @Transactional(readOnly = true)
    public List<ApplicationMessageResponse> listMessages(Long applicationId, String studentEmail) {
        User studentUser = userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));

        Application application = applicationRepository.findById(applicationId)
                .filter(app -> app.getDeletedAt() == null
                        && app.getStudent().getUserId().equals(studentUser.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));

        if (!ApplicationStatus.APPROVED.name().equalsIgnoreCase(application.getStatus())) {
            throw new BadRequestException("Messaging is available once your application is approved.");
        }

        return applicationMessageRepository.findByApplicationIdOrderByCreatedAtAsc(application.getId())
                .stream()
                .map(m -> toMessageResponse(m, application))
                .toList();
    }

    @Transactional
    public ApplicationMessageResponse sendMessage(
            Long applicationId,
            String studentEmail,
            SendApplicationMessageRequest request
    ) {
        User studentUser = userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));

        Application application = applicationRepository.findById(applicationId)
                .filter(app -> app.getDeletedAt() == null
                        && app.getStudent().getUserId().equals(studentUser.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));

        if (!ApplicationStatus.APPROVED.name().equalsIgnoreCase(application.getStatus())) {
            throw new BadRequestException("Messaging is available once your application is approved.");
        }

        ApplicationMessage message = new ApplicationMessage();
        message.setApplication(application);
        message.setSender(studentUser);
        message.setSenderRole("STUDENT");
        message.setMessageText(request.messageText().trim());
        ApplicationMessage saved = applicationMessageRepository.save(message);
        return toMessageResponse(saved, application);
    }

    private ApplicationMessageResponse toMessageResponse(ApplicationMessage m, Application application) {
        boolean isProvider = "PROVIDER".equalsIgnoreCase(m.getSenderRole());
        String senderName = isProvider
                ? application.getScholarship().getProvider().getOrganizationName()
                : (application.getStudent().getFirstName() + " " + application.getStudent().getLastName()).trim();
        String senderAvatarUrl = resolveAvatarUrl(isProvider, application);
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

    private String resolveAvatarUrl(boolean isProvider, Application application) {
        if (isProvider) {
            var provider = application.getScholarship().getProvider();
            String logo = provider.getLogoUrl();
            if (logo == null || logo.isBlank()) {
                return null;
            }
            return logo.startsWith("http") ? logo : "/api/provider/settings/logo/" + provider.getUserId();
        }
        var student = application.getStudent();
        String photo = student.getPhotoUrl();
        if (photo == null || photo.isBlank()) {
            return null;
        }
        return photo.startsWith("http") ? photo : "/api/student/settings/photo/" + student.getUserId();
    }

    @Transactional(readOnly = true)
    public TorVerificationResponse verifyTor(
            Long scholarshipId,
            String studentEmail,
            MultipartFile torFile
    ) {
        User studentUser = userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));

        StudentProfile student = studentProfileRepository.findById(studentUser.getId())
                .orElseThrow(() -> new BadRequestException("Complete your student profile before applying."));

        Scholarship scholarship = findActivePublishedScholarship(scholarshipId);
        return torVerificationService.verifyTor(torFile, student, scholarship);
    }

    @Transactional
    public StudentApplicationSubmitResponse submitApplication(
            Long scholarshipId,
            String studentEmail,
            MultipartFile torFile,
            List<Long> requirementIds,
            List<MultipartFile> files,
            String essaysJson
    ) {
        User studentUser = userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));

        StudentProfile student = studentProfileRepository.findById(studentUser.getId())
                .orElseThrow(() -> new BadRequestException("Complete your student profile before applying."));

        Scholarship scholarship = findActivePublishedScholarship(scholarshipId);

        if (applicationRepository.existsByScholarshipIdAndStudentUserIdAndDeletedAtIsNullAndStatusNot(
                scholarship.getId(),
                student.getUserId(),
                ApplicationStatus.CANCELLED.name()
        )) {
            throw new BadRequestException("You have already applied to this scholarship.");
        }

        List<String> ineligibleReasons = studentScholarshipService.getIneligibilityReasonsForApplication(
                scholarship,
                student
        );
        if (!ineligibleReasons.isEmpty()) {
            throw new BadRequestException(ineligibleReasons.getFirst());
        }

        // Verify TOR (Tika + PDFBox + Tess4J OCR + Name/GWA matching)
        TorVerificationResponse torResult = torVerificationService.verifyTor(torFile, student, scholarship);
        if (!torResult.eligibleToSubmit()) {
            throw new BadRequestException(torResult.statusMessage());
        }

        List<ScholarshipRequirement> requirements = requirementRepository
                .findByScholarshipIdOrderBySortOrderAsc(scholarship.getId());
        Map<Long, MultipartFile> uploadedByRequirement = mapUploadedFiles(requirementIds, files);
        Map<Long, String> detectedMimeByRequirement = new HashMap<>();

        for (ScholarshipRequirement req : requirements) {
            MultipartFile file = uploadedByRequirement.get(req.getId());
            if (file == null || file.isEmpty()) {
                throw new BadRequestException("Please upload the required document: " + req.getLabel());
            }
            String detectedMime = fileTypeValidationService.validateAndDetectMimeType(file, req.getLabel());
            detectedMimeByRequirement.put(req.getId(), detectedMime);
        }

        List<ScholarshipEssayPrompt> prompts = essayPromptRepository
                .findByScholarshipIdOrderBySortOrderAsc(scholarship.getId());
        Map<Long, String> answersByPrompt = parseEssayAnswers(essaysJson);

        for (ScholarshipEssayPrompt prompt : prompts) {
            String answer = answersByPrompt.get(prompt.getId());
            if (answer == null || answer.isBlank()) {
                continue;
            }
            int wordCount = countWords(answer);
            int maxWords = prompt.getMaxWords() != null ? prompt.getMaxWords() : 500;
            if (wordCount > maxWords) {
                throw new BadRequestException(
                        "Essay answer exceeds maximum word limit of " + maxWords + " words."
                );
            }
        }

        Application application = new Application();
        application.setScholarship(scholarship);
        application.setStudent(student);
        application.setStatus(ApplicationStatus.PENDING.name());
        application.setSubmittedAt(LocalDateTime.now());
        application.setStudentGwa(student.getGpa());
        application.setExtractedGwa(torResult.extractedGwa());
        application.setExtractedName(torResult.extractedName());
        application.setExtractedSchool(torResult.extractedSchool());
        application.setExtractedCourse(torResult.extractedCourse());
        application.setExtractedYearLevel(torResult.extractedYearLevel());
        application.setMatchPriority(torResult.matchPriority());
        application.setGwaCheckStatus("FULL_MATCH".equals(torResult.matchPriority()) ? "VERIFIED" : "NEEDS_REVIEW");
        application.setGwaCheckNotes(
                torResult.mismatchNotes().isEmpty()
                        ? "TOR verified"
                        : String.join("; ", torResult.mismatchNotes())
        );
        application.setGwaCheckedAt(LocalDateTime.now());

        Application savedApplication = applicationRepository.save(application);

        // Save TOR document
        String torMime = fileTypeValidationService.validateAndDetectMimeType(torFile, "TOR / Grade Slip");
        String torStoredPath = fileStorageService.storeApplicationDocument(savedApplication.getId(), torFile);
        ApplicationDocument torDoc = new ApplicationDocument();
        torDoc.setApplication(savedApplication);
        torDoc.setRequirement(null);
        torDoc.setDocCategory("TOR");
        torDoc.setOriginalFilename(
                torFile.getOriginalFilename() != null ? torFile.getOriginalFilename() : "tor-document"
        );
        torDoc.setFilePath(torStoredPath);
        torDoc.setMimeType(torMime);
        torDoc.setFileSizeBytes(torFile.getSize());
        torDoc.setExtractionStatus("VERIFIED");
        torDoc.setExtractedGwa(torResult.extractedGwa());
        torDoc.setExtractionNotes(torResult.statusMessage());
        torDoc.setExtractedAt(LocalDateTime.now());
        applicationDocumentRepository.save(torDoc);

        for (ScholarshipRequirement req : requirements) {
            MultipartFile file = uploadedByRequirement.get(req.getId());
            String storedPath = fileStorageService.storeApplicationDocument(savedApplication.getId(), file);

            ApplicationDocument doc = new ApplicationDocument();
            doc.setApplication(savedApplication);
            doc.setRequirement(req);
            doc.setDocCategory("REQUIREMENT");
            doc.setOriginalFilename(
                    file.getOriginalFilename() != null ? file.getOriginalFilename() : req.getDocCode()
            );
            doc.setFilePath(storedPath);
            doc.setMimeType(detectedMimeByRequirement.getOrDefault(req.getId(), file.getContentType()));
            doc.setFileSizeBytes(file.getSize());
            applicationDocumentRepository.save(doc);
        }

        for (ScholarshipEssayPrompt prompt : prompts) {
            String rawAnswer = answersByPrompt.get(prompt.getId());
            if (rawAnswer == null || rawAnswer.isBlank()) {
                continue;
            }
            String answer = rawAnswer.trim();
            ApplicationEssayAnswer essayAnswer = new ApplicationEssayAnswer();
            essayAnswer.setApplication(savedApplication);
            essayAnswer.setPrompt(prompt);
            essayAnswer.setAnswerText(answer);
            essayAnswer.setWordCount(countWords(answer));
            essayAnswerRepository.save(essayAnswer);
        }

        return new StudentApplicationSubmitResponse(
                savedApplication.getId(),
                savedApplication.getStatus(),
                savedApplication.getSubmittedAt()
        );
    }

    private Scholarship findActivePublishedScholarship(Long scholarshipId) {
        return scholarshipRepository.findById(scholarshipId)
                .filter(item -> item.getDeletedAt() == null && "PUBLISHED".equalsIgnoreCase(item.getStatus()))
                .filter(item -> item.getProvider().getUser().getDeleteStage() == DeleteStage.NONE
                        && item.getProvider().getUser().getDeletedAt() == null
                        && item.getProvider().getUser().getStatus() != Status.ARCHIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Scholarship program not found."));
    }

    private Map<Long, MultipartFile> mapUploadedFiles(
            List<Long> requirementIds,
            List<MultipartFile> files
    ) {
        Map<Long, MultipartFile> result = new HashMap<>();
        if (requirementIds == null && files == null) {
            return result;
        }
        if (requirementIds == null || files == null || requirementIds.size() != files.size()) {
            throw new BadRequestException("Uploaded document metadata does not match the attached files.");
        }
        for (int i = 0; i < requirementIds.size(); i++) {
            Long reqId = requirementIds.get(i);
            MultipartFile file = files.get(i);
            if (reqId != null && file != null) {
                result.put(reqId, file);
            }
        }
        return result;
    }

    private Map<Long, String> parseEssayAnswers(String essaysJson) {
        Map<Long, String> result = new HashMap<>();
        if (essaysJson == null || essaysJson.isBlank()) {
            return result;
        }
        try {
            List<EssayAnswerInput> parsed = OBJECT_MAPPER.readValue(
                    essaysJson,
                    new TypeReference<List<EssayAnswerInput>>() {}
            );
            for (EssayAnswerInput item : parsed) {
                if (item.promptId() != null && item.answerText() != null) {
                    result.put(item.promptId(), item.answerText().trim());
                }
            }
            return result;
        } catch (Exception ex) {
            throw new BadRequestException("Invalid essay response format.");
        }
    }

    private int countWords(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return 0;
        }
        return trimmed.split("\\s+").length;
    }
}
