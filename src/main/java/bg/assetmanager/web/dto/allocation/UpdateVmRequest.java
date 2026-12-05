package bg.assetmanager.web.dto.allocation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record UpdateVmRequest(
    String name,
    BigDecimal vcpuCount,
    BigDecimal ramGb,
    BigDecimal diskGb,
    BigDecimal vgpuCount,
    UUID assignedUserId,
    String assignedProject,
    LocalDate periodStart,
    LocalDate periodEnd,
    String osImage,
    String notes
) {}
