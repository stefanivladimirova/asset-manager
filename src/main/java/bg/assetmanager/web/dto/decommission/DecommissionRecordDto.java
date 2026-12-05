package bg.assetmanager.web.dto.decommission;

import java.time.Instant;
import java.util.UUID;

public record DecommissionRecordDto(
    Long id,
    UUID serverId,
    String serverHostname,
    String reason,
    String vmDisposition,
    UUID targetServerId,
    String targetServerHostname,
    int vmsAffected,
    String decommissionedBy,
    boolean mfaVerified,
    String notes,
    Instant createdAt
) {}
