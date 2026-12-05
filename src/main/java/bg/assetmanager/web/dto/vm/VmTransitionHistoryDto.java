package bg.assetmanager.web.dto.vm;

import bg.assetmanager.domain.server.VmStatus;

import java.time.Instant;

public record VmTransitionHistoryDto(
    Long id,
    VmStatus fromStatus,
    VmStatus toStatus,
    String triggerReason,
    String triggeredBy,
    String notes,
    Instant createdAt
) {}
