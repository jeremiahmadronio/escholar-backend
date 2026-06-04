package egov.scholarship.escholar.application.service;

import egov.scholarship.escholar.application.dto.ApplicationMessageResponse;
import egov.scholarship.escholar.application.dto.SendApplicationMessageRequest;
import egov.scholarship.escholar.application.dto.StudentContactInfoRequest;
import egov.scholarship.escholar.application.model.Application;
import egov.scholarship.escholar.application.model.ApplicationMessage;
import egov.scholarship.escholar.application.model.ApplicationStatus;
import egov.scholarship.escholar.application.repository.ApplicationMessageRepository;
import egov.scholarship.escholar.application.repository.ApplicationRepository;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Handles post-approval student grant coordination: contact information submission
 * and messaging with scholarship providers.
 */
@Service
@RequiredArgsConstructor
public class StudentApplicationCoordinationService {

    private final UserRepository userRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationMessageRepository applicationMessageRepository;

    /** Saves the student's contact number, preferred channel, and notes for an approved grant. */
    @Transactional
    public void submitContactInfo(
            Long applicationId,
            String studentEmail,
            StudentContactInfoRequest request
    ) {
        User studentUser = resolveStudentUser(studentEmail);
        Application application = resolveOwnedApprovedApplication(
                applicationId,
                studentUser.getId(),
                "Contact details can only be submitted for approved applications."
        );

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

    /** Lists grant coordination messages for an approved application owned by the student. */
    @Transactional(readOnly = true)
    public List<ApplicationMessageResponse> listMessages(Long applicationId, String studentEmail) {
        User studentUser = resolveStudentUser(studentEmail);
        Application application = resolveOwnedApprovedApplication(
                applicationId,
                studentUser.getId(),
                "Messaging is available once your application is approved."
        );

        return applicationMessageRepository.findByApplicationIdOrderByCreatedAtAsc(application.getId())
                .stream()
                .map(m -> toMessageResponse(m, application))
                .toList();
    }

    /** Sends a grant coordination message from the student to the provider. */
    @Transactional
    public ApplicationMessageResponse sendMessage(
            Long applicationId,
            String studentEmail,
            SendApplicationMessageRequest request
    ) {
        User studentUser = resolveStudentUser(studentEmail);
        Application application = resolveOwnedApprovedApplication(
                applicationId,
                studentUser.getId(),
                "Messaging is available once your application is approved."
        );

        ApplicationMessage message = new ApplicationMessage();
        message.setApplication(application);
        message.setSender(studentUser);
        message.setSenderRole("STUDENT");
        message.setMessageText(request.messageText().trim());
        ApplicationMessage saved = applicationMessageRepository.save(message);
        return toMessageResponse(saved, application);
    }

    private User resolveStudentUser(String studentEmail) {
        return userRepository
                .findByEmailIgnoreCaseAndDeleteStageNot(studentEmail, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student user not found."));
    }

    private Application resolveOwnedApprovedApplication(
            Long applicationId,
            Long studentUserId,
            String notApprovedMessage
    ) {
        Application application = applicationRepository.findById(applicationId)
                .filter(app -> app.getDeletedAt() == null
                        && app.getStudent().getUserId().equals(studentUserId))
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));

        if (!ApplicationStatus.APPROVED.name().equalsIgnoreCase(application.getStatus())) {
            throw new BadRequestException(notApprovedMessage);
        }
        return application;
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
}
