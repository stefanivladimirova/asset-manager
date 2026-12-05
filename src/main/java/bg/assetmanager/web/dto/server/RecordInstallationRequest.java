package bg.assetmanager.web.dto.server;

/**
 * Заявка за регистриране на инсталация (DELIVERED → INSTALLED).
 */
public record RecordInstallationRequest(
    String locationAddress,
    String locationBuilding,
    String locationRoom,
    String rackName,
    String rackUnit,
    String internalIp,
    String ipmiIp,
    String osHypervisor,
    String remoteConsoleUrl,
    String monitoringUrl,
    String notes
) {}
