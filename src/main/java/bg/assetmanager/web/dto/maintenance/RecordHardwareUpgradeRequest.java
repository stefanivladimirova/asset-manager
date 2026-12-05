package bg.assetmanager.web.dto.maintenance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record RecordHardwareUpgradeRequest(
    @NotBlank String changeType,   // UPGRADE, REPAIR, COMPONENT_REPLACED
    @NotBlank String component,    // RAM, DISK, CPU, GPU, PSU, OTHER
    String oldValue,
    @NotNull String newValue,
    BigDecimal cost,
    String notes
) {}
