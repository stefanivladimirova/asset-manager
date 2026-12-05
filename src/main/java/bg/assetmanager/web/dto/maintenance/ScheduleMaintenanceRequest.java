package bg.assetmanager.web.dto.maintenance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

public record ScheduleMaintenanceRequest(
    @NotBlank String maintenanceType,   // PLANNED, EMERGENCY, UPGRADE, INSPECTION
    String description,
    @NotNull Instant scheduledStart,
    Instant scheduledEnd,
    UUID technicianId,
    String externalTicketRef
) {}
