package bg.assetmanager.web.dto.server;

import bg.assetmanager.domain.server.ServerEvent;
import bg.assetmanager.domain.server.ServerStatus;

import java.time.Instant;

public record TransitionHistoryEntry(
    Long id,
    ServerStatus fromStatus,
    ServerStatus toStatus,
    ServerEvent triggerEvent,
    String triggeredByUsername,
    boolean mfaVerified,
    String notes,
    Instant createdAt
) {}
