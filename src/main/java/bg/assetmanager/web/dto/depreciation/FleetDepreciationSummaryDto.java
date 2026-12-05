package bg.assetmanager.web.dto.depreciation;

import java.math.BigDecimal;
import java.util.List;

/**
 * Агрегиран амортизационен отчет за целия флот от сървъри.
 */
public record FleetDepreciationSummaryDto(
    int totalServers,
    int serversWithFinancialData,
    int fullyDepreciatedServers,

    BigDecimal totalOriginalValue,
    BigDecimal totalCurrentBookValue,
    BigDecimal totalAccumulatedDepreciation,
    BigDecimal totalAnnualDepreciation,
    BigDecimal totalMonthlyPowerCost,
    BigDecimal totalCostOfOwnershipToDate,

    List<DepreciationReportDto> servers
) {}
