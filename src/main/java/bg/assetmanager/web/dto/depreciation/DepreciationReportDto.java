package bg.assetmanager.web.dto.depreciation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Детайлен амортизационен отчет за един сървър.
 * Всички стойности се изчисляват динамично — нищо не се пази в БД.
 */
public record DepreciationReportDto(
    UUID serverId,
    String hostname,
    String inventoryNumber,
    String accountingNumber,

    // Входни данни
    LocalDate purchaseDate,
    BigDecimal purchasePriceExclVat,
    Integer usefulLifeYears,

    // Линейна амортизация
    BigDecimal annualDepreciation,
    BigDecimal monthlyDepreciation,
    BigDecimal accumulatedDepreciation,
    BigDecimal currentBookValue,

    // Статус
    boolean fullyDepreciated,
    LocalDate fullyDepreciatedOn,   // purchaseDate + usefulLifeYears
    long daysInService,
    double percentDepreciated,

    // TCO (общa стойност на притежаване)
    BigDecimal monthlyPowerCost,
    BigDecimal totalPowerCostToDate,
    BigDecimal totalRepairCostsToDate,
    BigDecimal totalCostOfOwnershipToDate  // purchase + power + repairs
) {}
