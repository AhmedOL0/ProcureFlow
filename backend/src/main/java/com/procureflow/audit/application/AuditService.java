package com.procureflow.audit.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.audit.domain.AuditEvent;
import com.procureflow.audit.infrastructure.AuditEventRepository;
import com.procureflow.organization.application.TenantProvisioning;
import com.procureflow.shared.document.Spreadsheet;
import com.procureflow.shared.web.ApiException;
import com.procureflow.shared.web.Paged;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Append-only audit trail. Events persist AFTER_COMMIT in a fresh
 * transaction wrapped in a catch-and-log, so an audit failure can never
 * turn settled business work into a 500. Reads are admin-only at the API
 * boundary; rows are tenant-scoped (cross-tenant reads answer 404/empty).
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditEventRepository events;
    private final TenantProvisioning tenants;
    private final ObjectMapper json;

    public AuditService(AuditEventRepository events, TenantProvisioning tenants, ObjectMapper json) {
        this.events = events;
        this.tenants = tenants;
        this.json = json;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onAudit(AuditTrailLogged event) {
        try {
            events.save(new AuditEvent(
                    tenants.requireTenantId(event.tenantSlug()),
                    event.actorId(),
                    event.action(),
                    event.entityType(),
                    event.entityId(),
                    toJson(event.before()),
                    toJson(event.after())));
        } catch (RuntimeException e) {
            log.error("Audit write failed for action {} (business work already committed)", event.action(), e);
        }
    }

    /**
     * Paged trail read: same newest-first order and filter branches as the
     * original list, but bounded — the trail grows forever, so unbounded
     * reads were the first scalability wall. A non-blank {@code q} narrows
     * server-side over action and entity type, so the trail search counts
     * every page instead of the loaded one.
     */
    @Transactional(readOnly = true)
    public Paged<AuditEvent> page(
            String tenantSlug, String entityType, UUID entityId, String q, int page, int size) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        PageRequest pageable = PageRequest.of(page, size);
        String query = q == null || q.isBlank() ? "" : q;
        Page<AuditEvent> found;
        if (query.isEmpty()) {
            if (entityType == null && entityId == null) {
                found = events.findAllByTenantIdOrderByCreatedAtDesc(tenantId, pageable);
            } else if (entityType != null && entityId == null) {
                found = events.findAllByTenantIdAndEntityTypeOrderByCreatedAtDesc(tenantId, entityType, pageable);
            } else if (entityType == null) {
                found = events.findAllByTenantIdAndEntityIdOrderByCreatedAtDesc(tenantId, entityId, pageable);
            } else {
                found = events.findAllByTenantIdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(
                        tenantId, entityType, entityId, pageable);
            }
        } else if (entityType != null && entityId == null) {
            found = events.searchByTenantIdAndEntityTypeOrderByCreatedAtDesc(
                    tenantId, entityType, query, pageable);
        } else if (entityType == null && entityId != null) {
            found = events.searchByTenantIdAndEntityIdOrderByCreatedAtDesc(tenantId, entityId, query, pageable);
        } else if (entityType != null) {
            found = events.searchByTenantIdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(
                    tenantId, entityType, entityId, query, pageable);
        } else {
            found = events.searchByTenantIdOrderByCreatedAtDesc(tenantId, query, pageable);
        }
        return Paged.of(found.getContent(), page, size, found.getTotalElements());
    }

    /**
     * Full filtered trail for xlsx export. Reuses the paged branches above
     * (count, then one bounded fetch) so filters cannot drift between the
     * list and the file. Payloads stay out: the export carries who/what/when,
     * before/after JSON stays in the trail UI. Deliberately unaudited — an
     * export row inside the exported trail is self-reference noise, and the
     * endpoint already requires audit:read.
     */
    @Transactional(readOnly = true)
    public List<AuditEvent> exportRows(
            String tenantSlug, String entityType, UUID entityId, String q) {
        long total = page(tenantSlug, entityType, entityId, q, 0, 1).totalElements();
        if (total > Spreadsheet.MAX_EXPORT_ROWS) {
            throw ApiException.badRequest(
                    "EXPORT_TOO_LARGE",
                    "Export is limited to " + Spreadsheet.MAX_EXPORT_ROWS
                            + " rows; narrow the filters",
                    Map.of("matching", String.valueOf(total)));
        }
        if (total == 0) {
            return List.of();
        }
        return page(tenantSlug, entityType, entityId, q, 0, (int) total).content();
    }

    private String toJson(Map<String, Object> payload) {
        if (payload == null) {
            return null;
        }
        try {
            return json.writeValueAsString(redacted(payload));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw ApiException.badRequest("AUDIT_PAYLOAD", "Audit payload is not serializable");
        }
    }

    /**
     * Central sensitive-field guard. Producers are told to send plain maps,
     * but a single stray {@code passwordHash} or bearer token must never
     * reach a stored, admin-readable row — so keys naming secrets are masked
     * here, one level deep, regardless of producer discipline.
     */
    static Map<String, Object> redacted(Map<String, Object> payload) {
        LinkedHashMap<String, Object> safe = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : payload.entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey().toLowerCase(Locale.ROOT);
            if (isSensitive(key)) {
                safe.put(entry.getKey(), "[REDACTED]");
            } else {
                safe.put(entry.getKey(), redactValue(entry.getValue()));
            }
        }
        return safe;
    }

    private static boolean isSensitive(String key) {
        return key.contains("password")
                || key.contains("token")
                || key.contains("secret")
                || key.contains("authorization")
                || key.contains("apikey")
                || key.contains("api_key")
                || key.contains("credential")
                || key.contains("hash");
    }

    private static Object redactValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            LinkedHashMap<String, Object> nested = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = entry.getKey() == null ? "" : String.valueOf(entry.getKey());
                String lower = key.toLowerCase(Locale.ROOT);
                nested.put(key, isSensitive(lower) ? "[REDACTED]" : redactValue(entry.getValue()));
            }
            return nested;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(AuditService::redactValue).toList();
        }
        return value;
    }
}
