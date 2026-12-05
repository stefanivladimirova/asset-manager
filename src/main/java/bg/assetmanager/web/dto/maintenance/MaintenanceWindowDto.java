package bg.assetmanager.web.dto.maintenance;

import java.time.Instant;
import java.util.UUID;

public record MaintenanceWindowDto(
    Long id,
    UUID serverId,
    String serverHostname,
    String maintenanceType,
    String description,
    Instant scheduledStart,
    Instant scheduledEnd,
    Instant actualStart,
    Instant actualEnd,
    String status,
    String technicianUsername,
    String externalTicketRef,
    String findings,
    String actionsTaken,
    String createdBy,
    Instant createdAt,
    Instant updatedAt
) {}
