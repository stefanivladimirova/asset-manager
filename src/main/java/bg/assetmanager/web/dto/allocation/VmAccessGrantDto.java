package bg.assetmanager.web.dto.allocation;

import java.time.Instant;
import java.util.UUID;

public record VmAccessGrantDto(
    Long id,
    UUID vmId,
    UUID userId,
    String username,
    String accessRole,
    String grantedBy,
    Instant grantedAt
) {}
