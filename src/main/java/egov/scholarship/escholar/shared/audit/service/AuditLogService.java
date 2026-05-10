package egov.scholarship.escholar.shared.audit.service;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.shared.audit.model.AuditLog;
import egov.scholarship.escholar.shared.audit.repository.AuditLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public void log(
            User actor,
            String action,
            String entityType,
            Long entityId,
            Map<String, Object> oldValues,
            Map<String, Object> newValues,
            String remarks,
            HttpServletRequest httpRequest
    ) {
        AuditLog entry = new AuditLog();
        entry.setActor(actor);
        if (actor != null) {
            entry.setActorRole(actor.getRole());
            entry.setActorLabel(actor.getEmail());
        }
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setOldValues(oldValues);
        entry.setNewValues(newValues);
        entry.setRemarks(truncate(remarks, 255));
        if (httpRequest != null) {
            entry.setIpAddress(truncate(httpRequest.getRemoteAddr(), 45));
            entry.setUserAgent(truncate(httpRequest.getHeader("User-Agent"), 255));
        }
        auditLogRepository.save(entry);
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
