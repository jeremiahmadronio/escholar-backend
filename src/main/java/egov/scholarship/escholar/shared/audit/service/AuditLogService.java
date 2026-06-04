package egov.scholarship.escholar.shared.audit.service;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.shared.audit.dto.AuditLogSummaryResponse;
import egov.scholarship.escholar.shared.audit.model.AuditLog;
import egov.scholarship.escholar.shared.audit.repository.AuditLogRepository;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/** Records and queries system audit trail events. */
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    /** Saves an audit log entry with actor details, before/after snapshots, and request metadata. */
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

    /** Returns a paginated list of audit log entries filtered by search text and actor role. */
    @Transactional(readOnly = true)
    public Page<AuditLogSummaryResponse> listAuditLogTable(
            String search,
            String role,
            Pageable pageable
    ) {
        FilterParams filters = resolveFilters(search, role);
        return auditLogRepository.findAuditLogTablePage(
                filters.filterByRole(),
                filters.actorRole(),
                filters.filterBySearch(),
                filters.searchPattern(),
                pageable
        );
    }

    /** Returns the latest 50 audit log entries involving the given user. */
    @Transactional(readOnly = true)
    public List<AuditLogSummaryResponse> listUserActivity(Long userId) {
        return auditLogRepository.findByActorOrTargetUserId(
                userId,
                PageRequest.of(0, 50)
        );
    }

    /** Exports up to 1,000 filtered audit log entries as a CSV string. */
    @Transactional(readOnly = true)
    public String exportAuditLogsCsv(String search, String role) {
        FilterParams filters = resolveFilters(search, role);
        Page<AuditLogSummaryResponse> page = auditLogRepository.findAuditLogTablePage(
                filters.filterByRole(),
                filters.actorRole(),
                filters.filterBySearch(),
                filters.searchPattern(),
                PageRequest.of(0, 1000, Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        StringBuilder csv = new StringBuilder("ID,Performed By,Role,Action,Entity Type,Entity ID,Remarks,IP Address,Timestamp\n");
        for (AuditLogSummaryResponse row : page.getContent()) {
            csv.append(row.id()).append(',')
                    .append(escapeCsv(row.performedBy())).append(',')
                    .append(escapeCsv(row.actorRole() != null ? row.actorRole() : "SYSTEM")).append(',')
                    .append(escapeCsv(row.action())).append(',')
                    .append(escapeCsv(row.entityType())).append(',')
                    .append(row.entityId() != null ? row.entityId() : "").append(',')
                    .append(escapeCsv(row.remarks())).append(',')
                    .append(escapeCsv(row.ipAddress())).append(',')
                    .append(row.createdAt() != null ? row.createdAt() : "")
                    .append('\n');
        }
        return csv.toString();
    }

    private FilterParams resolveFilters(String search, String role) {
        boolean filterBySearch = search != null && !search.isBlank();
        String searchPattern = filterBySearch
                ? "%" + search.trim().toLowerCase() + "%"
                : "";

        boolean filterByRole = false;
        Role actorRole = Role.ADMIN;

        if (role != null && !role.isBlank() && !"ALL".equalsIgnoreCase(role.trim())) {
            try {
                actorRole = Role.valueOf(role.trim().toUpperCase());
                filterByRole = true;
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("Invalid role filter: " + role);
            }
        }

        return new FilterParams(filterByRole, actorRole, filterBySearch, searchPattern);
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        String escaped = value.replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private record FilterParams(
            boolean filterByRole,
            Role actorRole,
            boolean filterBySearch,
            String searchPattern
    ) {
    }
}
