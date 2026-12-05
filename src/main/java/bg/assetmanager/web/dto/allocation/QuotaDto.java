package bg.assetmanager.web.dto.allocation;

import java.math.BigDecimal;

public record QuotaDto(
    Long id,
    String targetType,   // "USER" or "PROJECT"
    String targetName,   // username or project name
    BigDecimal maxVcpu,
    BigDecimal maxRamGb,
    BigDecimal maxDiskGb,
    BigDecimal maxVgpu,
    BigDecimal usedVcpu,
    BigDecimal usedRamGb,
    BigDecimal usedDiskGb,
    String notes
) {}
