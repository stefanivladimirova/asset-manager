package bg.assetmanager.web.dto.depreciation;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Един ред от месечния амортизационен план.
 */
public record DepreciationScheduleEntryDto(
    int year,
    int month,
    LocalDate periodStart,
    BigDecimal depreciation,
    BigDecimal accumulatedDepreciation,
    BigDecimal bookValueAtEnd
) {}
