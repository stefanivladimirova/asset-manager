package bg.assetmanager.web.dto.maintenance;

import java.time.LocalDate;
import java.util.UUID;

public record WarrantyAlertDto(
    UUID serverId,
    String hostname,
    String inventoryNumber,
    LocalDate warrantyExpiryDate,
    long daysUntilExpiry,
    boolean expired
) {}
