package bg.assetmanager.web.dto.repair;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RecordRepairCostRequest(
    LocalDate repairDate,
    BigDecimal amount,
    String description,
    boolean underWarranty
) {}
