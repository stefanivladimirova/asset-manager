package bg.assetmanager.web.dto.repair;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record RepairCostDto(
    Long id,
    LocalDate repairDate,
    BigDecimal amount,
    String description,
    boolean underWarranty,
    String recordedByUsername,
    Instant createdAt
) {}
