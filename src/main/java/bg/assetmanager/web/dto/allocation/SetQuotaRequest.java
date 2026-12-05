package bg.assetmanager.web.dto.allocation;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record SetQuotaRequest(
    UUID userId,          // either userId or projectName required
    String projectName,
    BigDecimal maxVcpu,
    BigDecimal maxRamGb,
    BigDecimal maxDiskGb,
    BigDecimal maxVgpu,
    String notes
) {}
