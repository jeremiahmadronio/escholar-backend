package egov.scholarship.escholar.student.service;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserCredential;
import egov.scholarship.escholar.auth.repository.UserCredentialRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.provider.dto.LockProviderRequest;
import egov.scholarship.escholar.shared.audit.service.AuditLogService;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import egov.scholarship.escholar.student.model.StudentProfile;
import egov.scholarship.escholar.student.repository.StudentProfileRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Handles student account lifecycle transitions (archive, temporary/permanent
 * delete, and restore) along with audit trail recording.
 */
@Service
@RequiredArgsConstructor
public class StudentAccountStatusService {

    private static final String ENTITY_STUDENT = "STUDENT";

    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final AuditLogService auditLogService;

    /** Locks or unlocks a student account and records the action in the audit log. */
    @Transactional
    public void lockStudent(
            Long studentId,
            LockProviderRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        StudentProfile profile = findActiveStudent(studentId);
        User actor = resolveCurrentUser(authentication);
        User user = profile.getUser();
        UserCredential credential = userCredentialRepository.findById(studentId).orElse(null);

        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("status", user.getStatus().name());
        oldValues.put("statusRemarks", user.getStatusRemarks());
        oldValues.put("lockedUntil", credential != null ? credential.getLockedUntil() : null);

        String remarks = (request != null && request.remarks() != null && !request.remarks().isBlank())
                ? request.remarks().trim()
                : null;
        LocalDateTime lockUntil = request != null ? request.lockUntil() : null;

        user.setStatus(Status.LOCK);
        user.setStatusRemarks(remarks);
        userRepository.save(user);

        if (credential != null) {
            credential.setLockedUntil(lockUntil);
            userCredentialRepository.save(credential);
        }

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("status", user.getStatus().name());
        newValues.put("statusRemarks", user.getStatusRemarks());
        newValues.put("lockedUntil", lockUntil);

        auditLogService.log(
                actor,
                "LOCK_STUDENT",
                ENTITY_STUDENT,
                studentId,
                oldValues,
                newValues,
                remarks != null ? remarks : "Student account locked",
                httpRequest
        );
    }

    /** Moves an active student account to archived status. */
    @Transactional
    public void archiveStudent(
            Long studentId,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        StudentProfile profile = findActiveStudent(studentId);
        User actor = resolveCurrentUser(authentication);
        User user = profile.getUser();

        Map<String, Object> oldValues = Map.of("status", user.getStatus().name());
        user.setStatus(Status.ARCHIVE);
        userRepository.save(user);

        auditLogService.log(
                actor,
                "ARCHIVE_STUDENT",
                ENTITY_STUDENT,
                studentId,
                oldValues,
                Map.of("status", user.getStatus().name()),
                "Student account archived",
                httpRequest
        );
    }

    /** Soft-deletes a student account so it can still be restored before purge. */
    @Transactional
    public void temporaryDeleteStudent(
            Long studentId,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        StudentProfile profile = findActiveStudent(studentId);
        User user = profile.getUser();
        if (user.getDeleteStage() == DeleteStage.SOFT_DELETE) {
            throw new BadRequestException("Student account is already temporarily deleted.");
        }

        User actor = resolveCurrentUser(authentication);
        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("status", user.getStatus().name());
        oldValues.put("deleteStage", user.getDeleteStage().name());
        oldValues.put("deletedAt", user.getDeletedAt());

        user.setDeleteStage(DeleteStage.SOFT_DELETE);
        user.setDeletedAt(LocalDateTime.now());
        user.setStatus(Status.INACTIVE);
        userRepository.save(user);

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("status", user.getStatus().name());
        newValues.put("deleteStage", user.getDeleteStage().name());
        newValues.put("deletedAt", user.getDeletedAt());

        auditLogService.log(
                actor,
                "TEMP_DELETE_STUDENT",
                ENTITY_STUDENT,
                studentId,
                oldValues,
                newValues,
                "Student account temporarily deleted",
                httpRequest
        );
    }

    /** Permanently marks a student account as hard-deleted and removes OAuth links. */
    @Transactional
    public void permanentDeleteStudent(
            Long studentId,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        StudentProfile profile = findActiveStudent(studentId);
        User actor = resolveCurrentUser(authentication);
        User user = profile.getUser();

        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("status", user.getStatus().name());
        oldValues.put("deleteStage", user.getDeleteStage().name());
        oldValues.put("deletedAt", user.getDeletedAt());
        oldValues.put("purgedAt", user.getPurgedAt());

        LocalDateTime now = LocalDateTime.now();
        user.setDeleteStage(DeleteStage.HARD_DELETE);
        if (user.getDeletedAt() == null) {
            user.setDeletedAt(now);
        }
        user.setPurgedAt(now);
        user.setStatus(Status.INACTIVE);
        userRepository.save(user);

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("status", user.getStatus().name());
        newValues.put("deleteStage", user.getDeleteStage().name());
        newValues.put("deletedAt", user.getDeletedAt());
        newValues.put("purgedAt", user.getPurgedAt());

        auditLogService.log(
                actor,
                "PERMANENT_DELETE_STUDENT",
                ENTITY_STUDENT,
                studentId,
                oldValues,
                newValues,
                "Student account permanently deleted",
                httpRequest
        );
    }

    /** Restores an archived or soft-deleted student account back to active status. */
    @Transactional
    public void restoreStudent(
            Long studentId,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        StudentProfile profile = studentProfileRepository
                .findByUserIdWithUserAnyStage(studentId, Role.STUDENT)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found"));

        User user = profile.getUser();
        if (user.getDeleteStage() == DeleteStage.HARD_DELETE) {
            throw new BadRequestException("Permanently deleted student accounts cannot be restored.");
        }

        User actor = resolveCurrentUser(authentication);
        UserCredential credential = userCredentialRepository.findById(studentId).orElse(null);

        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("status", user.getStatus().name());
        oldValues.put("deleteStage", user.getDeleteStage().name());
        oldValues.put("deletedAt", user.getDeletedAt());
        oldValues.put("lockedUntil", credential != null ? credential.getLockedUntil() : null);

        user.setStatus(Status.ACTIVE);
        user.setDeleteStage(DeleteStage.NONE);
        user.setDeletedAt(null);
        userRepository.save(user);

        if (credential != null) {
            credential.setLockedUntil(null);
            credential.setFailedLoginAttempts(0);
            userCredentialRepository.save(credential);
        }

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("status", user.getStatus().name());
        newValues.put("deleteStage", user.getDeleteStage().name());
        newValues.put("deletedAt", null);
        newValues.put("lockedUntil", null);

        auditLogService.log(
                actor,
                "RESTORE_STUDENT",
                ENTITY_STUDENT,
                studentId,
                oldValues,
                newValues,
                "Student account restored",
                httpRequest
        );
    }

    private StudentProfile findActiveStudent(Long studentId) {
        return studentProfileRepository
                .findByUserIdWithUser(studentId, Role.STUDENT, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found"));
    }

    private User resolveCurrentUser(Authentication authentication) {
        return userRepository.findByEmailIgnoreCaseAndDeleteStageNot(authentication.getName(), DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found"));
    }
}
