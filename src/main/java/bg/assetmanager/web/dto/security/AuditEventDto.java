package bg.assetmanager.web.dto.security;

import bg.assetmanager.domain.audit.AuditLog;

import java.time.Instant;

public record AuditEventDto(
    Long id,
    String entityType,
    String entityId,
    String action,
    String performedBy,
    String ipAddress,
    boolean mfaVerified,
    String description,
    Instant occurredAt
) {
    public static AuditEventDto from(AuditLog log) {
        return new AuditEventDto(
            log.getId(),
            log.getEntityType(),
            log.getEntityId(),
            log.getAction(),
            log.getPerformedByUsername(),
            log.getIpAddress(),
            log.isMfaVerified(),
            log.getDescription(),
            log.getCreatedAt()
        );
    }
}
