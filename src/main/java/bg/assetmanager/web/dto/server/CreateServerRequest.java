package bg.assetmanager.web.dto.server;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Заявка за регистриране на нов сървър (статус REQUESTED).
 * Inventory number се генерира автоматично при доставка.
 */
public record CreateServerRequest(
    @NotBlank String hostname,

    // Технически (незадължителни при първоначална заявка)
    String manufacturer,
    String model,
    String cpuSpecs,
    @Positive Integer ramGb,
    String diskSpecs,
    @Positive Integer cpuCores,
    @Positive Integer totalDiskGb,
    String gpuSpecs,
    String psuSpecs,
    String osHypervisor,

    // Местоположение
    String locationAddress,
    String locationBuilding,
    String locationRoom,
    String rackName,
    String rackUnit,

    // Мрежа
    String internalIp,
    String publicIp,
    String ipmiIp,

    // Финанси
    LocalDate purchaseDate,
    LocalDate warrantyExpiryDate,
    BigDecimal purchasePriceExclVat,
    Integer usefulLifeYears,
    BigDecimal monthlyPowerCost,
    String supplierName,

    // Документи
    String invoiceUrl,
    String warrantyCardUrl,
    String remoteConsoleUrl,
    String monitoringUrl,
    String datasheetUrl,

    String notes
) {}
