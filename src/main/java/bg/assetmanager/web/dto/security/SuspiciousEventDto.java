package bg.assetmanager.web.dto.security;

import java.time.Instant;

public record SuspiciousEventDto(
    Long id,
    String action,
    String entityType,
    String entityId,
    String performedBy,
    String ipAddress,
    boolean mfaVerified,
    String description,
    Instant occurredAt
) {}
