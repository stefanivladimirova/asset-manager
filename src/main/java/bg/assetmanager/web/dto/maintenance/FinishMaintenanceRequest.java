package bg.assetmanager.web.dto.maintenance;

public record FinishMaintenanceRequest(
    String findings,
    String actionsTaken,
    String notes      // passed to State Machine transition
) {}
