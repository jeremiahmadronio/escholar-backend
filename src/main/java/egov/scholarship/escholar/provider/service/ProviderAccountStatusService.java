package egov.scholarship.escholar.provider.service;

import egov.scholarship.escholar.application.repository.ApplicationRepository;
import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.model.UserCredential;
import egov.scholarship.escholar.auth.repository.UserCredentialRepository;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.provider.dto.AccountStatusRemarksRequest;
import egov.scholarship.escholar.provider.dto.LockProviderRequest;
import egov.scholarship.escholar.provider.dto.ProviderResponse;
import egov.scholarship.escholar.provider.model.ProviderProfile;
import egov.scholarship.escholar.provider.repository.ProviderProfileRepository;
import egov.scholarship.escholar.shared.audit.service.AuditLogService;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Handles provider account lifecycle transitions (lock, archive, temporary/permanent
 * delete, and restore) along with audit trail recording.
 */
@Service
@RequiredArgsConstructor
public class ProviderAccountStatusService {

    private static final String PROVIDER_INACTIVE_CLOSURE_REMARK =
            "Scholarship program closed because the provider account is no longer active.";

    private final UserRepository userRepository;
    private final ApplicationRepository applicationRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final AuditLogService auditLogService;
    private final ProviderSupport providerSupport;

    /** Locks or unlocks a provider account and records the change in the audit log. */
    @Transactional
    public ProviderResponse lockProvider(
            Long providerId,
            LockProviderRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderProfile profile = providerSupport.findActiveProvider(providerId);
        User actor = providerSupport.resolveCurrentUser(authentication);
        User user = profile.getUser();
        UserCredential credential = userCredentialRepository.findById(providerId).orElse(null);

        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("status", user.getStatus().name());
        oldValues.put("statusRemarks", user.getStatusRemarks());
        oldValues.put("lockedUntil", credential != null ? credential.getLockedUntil() : null);

        String remarks = request != null ? providerSupport.trimToNull(request.remarks()) : null;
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
                "LOCK_PROVIDER",
                ProviderSupport.ENTITY_PROVIDER,
                providerId,
                oldValues,
                newValues,
                remarks != null ? remarks : "Provider account locked",
                httpRequest
        );

        return providerSupport.toResponseWithDocuments(profile);
    }

    /** Archives a provider account and closes its pending applications. */
    @Transactional
    public ProviderResponse archiveProvider(
            Long providerId,
            AccountStatusRemarksRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderProfile profile = providerSupport.findActiveProvider(providerId);
        User actor = providerSupport.resolveCurrentUser(authentication);
        User user = profile.getUser();

        Map<String, Object> oldValues = Map.of("status", user.getStatus().name());
        String remarks = request != null ? providerSupport.trimToNull(request.remarks()) : null;

        user.setStatus(Status.ARCHIVE);
        userRepository.save(user);

        auditLogService.log(
                actor,
                "ARCHIVE_PROVIDER",
                ProviderSupport.ENTITY_PROVIDER,
                providerId,
                oldValues,
                Map.of("status", user.getStatus().name()),
                remarks != null ? remarks : "Provider account archived",
                httpRequest
        );

        return providerSupport.toResponseWithDocuments(profile);
    }

    /** Soft-deletes a provider account and closes its pending applications. */
    @Transactional
    public ProviderResponse temporaryDeleteProvider(
            Long providerId,
            AccountStatusRemarksRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderProfile profile = providerSupport.findActiveProvider(providerId);
        User user = profile.getUser();
        if (user.getDeleteStage() == DeleteStage.SOFT_DELETE) {
            throw new BadRequestException("Provider account is already temporarily deleted.");
        }

        User actor = providerSupport.resolveCurrentUser(authentication);
        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("status", user.getStatus().name());
        oldValues.put("deleteStage", user.getDeleteStage().name());
        oldValues.put("deletedAt", user.getDeletedAt());

        String remarks = request != null ? providerSupport.trimToNull(request.remarks()) : null;
        user.setDeleteStage(DeleteStage.SOFT_DELETE);
        user.setDeletedAt(LocalDateTime.now());
        user.setStatus(Status.INACTIVE);
        userRepository.save(user);

        applicationRepository.closePendingApplicationsForProvider(
                providerId,
                LocalDateTime.now(),
                PROVIDER_INACTIVE_CLOSURE_REMARK
        );

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("status", user.getStatus().name());
        newValues.put("deleteStage", user.getDeleteStage().name());
        newValues.put("deletedAt", user.getDeletedAt());

        auditLogService.log(
                actor,
                "TEMP_DELETE_PROVIDER",
                ProviderSupport.ENTITY_PROVIDER,
                providerId,
                oldValues,
                newValues,
                remarks != null ? remarks : "Provider account temporarily deleted",
                httpRequest
        );

        return providerSupport.toResponseWithDocuments(profile);
    }

    /** Permanently marks a provider account as hard-deleted and closes pending applications. */
    @Transactional
    public ProviderResponse permanentDeleteProvider(
            Long providerId,
            AccountStatusRemarksRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderProfile profile = providerSupport.findActiveProvider(providerId);
        User actor = providerSupport.resolveCurrentUser(authentication);
        User user = profile.getUser();

        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("status", user.getStatus().name());
        oldValues.put("deleteStage", user.getDeleteStage().name());
        oldValues.put("deletedAt", user.getDeletedAt());
        oldValues.put("purgedAt", user.getPurgedAt());

        LocalDateTime now = LocalDateTime.now();
        String remarks = request != null ? providerSupport.trimToNull(request.remarks()) : null;

        user.setDeleteStage(DeleteStage.HARD_DELETE);
        if (user.getDeletedAt() == null) {
            user.setDeletedAt(now);
        }
        user.setPurgedAt(now);
        user.setStatus(Status.INACTIVE);
        userRepository.save(user);

        applicationRepository.closePendingApplicationsForProvider(
                providerId,
                now,
                PROVIDER_INACTIVE_CLOSURE_REMARK
        );

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("status", user.getStatus().name());
        newValues.put("deleteStage", user.getDeleteStage().name());
        newValues.put("deletedAt", user.getDeletedAt());
        newValues.put("purgedAt", user.getPurgedAt());

        auditLogService.log(
                actor,
                "PERMANENT_DELETE_PROVIDER",
                ProviderSupport.ENTITY_PROVIDER,
                providerId,
                oldValues,
                newValues,
                remarks != null ? remarks : "Provider account permanently deleted",
                httpRequest
        );

        return providerSupport.toResponseWithDocuments(profile);
    }

    /** Restores an archived or soft-deleted provider account back to active status. */
    @Transactional
    public ProviderResponse restoreProvider(
            Long providerId,
            AccountStatusRemarksRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ProviderProfile profile = providerProfileRepository.findByUserIdWithUserAnyStage(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found"));

        User user = profile.getUser();
        if (user.getDeleteStage() == DeleteStage.HARD_DELETE) {
            throw new BadRequestException("Permanently deleted provider accounts cannot be restored.");
        }

        User actor = providerSupport.resolveCurrentUser(authentication);
        UserCredential credential = userCredentialRepository.findById(providerId).orElse(null);

        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("status", user.getStatus().name());
        oldValues.put("deleteStage", user.getDeleteStage().name());
        oldValues.put("deletedAt", user.getDeletedAt());
        oldValues.put("lockedUntil", credential != null ? credential.getLockedUntil() : null);

        String remarks = request != null ? providerSupport.trimToNull(request.remarks()) : null;
        user.setStatus(Status.ACTIVE);
        user.setDeleteStage(DeleteStage.NONE);
        user.setDeletedAt(null);
        user.setStatusRemarks(remarks);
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
                "RESTORE_PROVIDER",
                ProviderSupport.ENTITY_PROVIDER,
                providerId,
                oldValues,
                newValues,
                remarks != null ? remarks : "Provider account restored",
                httpRequest
        );

        return providerSupport.toResponseWithDocuments(profile);
    }
}
