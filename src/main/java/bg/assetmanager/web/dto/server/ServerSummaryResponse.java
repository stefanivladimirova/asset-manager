package bg.assetmanager.web.dto.server;

import bg.assetmanager.domain.server.ServerStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.UUID;

/**
 * Компактен изглед за списък на сървъри — GET /servers.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ServerSummaryResponse(
    UUID id,
    String hostname,
    String inventoryNumber,
    ServerStatus status,
    String manufacturer,
    String model,
    Integer ramGb,
    Integer cpuCores,
    Integer totalDiskGb,
    String locationBuilding,
    String locationRoom,
    boolean warrantyExpired,
    Instant createdAt
) {}
