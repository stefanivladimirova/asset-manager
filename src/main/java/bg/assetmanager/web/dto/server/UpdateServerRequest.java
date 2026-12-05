package bg.assetmanager.web.dto.server;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Заявка за редактиране на сървър — всички полета са незадължителни (partial update).
 */
public record UpdateServerRequest(
    String manufacturer,
    String model,
    String cpuSpecs,
    Integer ramGb,
    String diskSpecs,
    Integer cpuCores,
    Integer totalDiskGb,
    String gpuSpecs,
    String psuSpecs,
    String osHypervisor,

    String locationAddress,
    String locationBuilding,
    String locationRoom,
    String rackName,
    String rackUnit,

    String internalIp,
    String publicIp,
    String ipmiIp,

    LocalDate purchaseDate,
    LocalDate warrantyExpiryDate,
    BigDecimal purchasePriceExclVat,
    Integer usefulLifeYears,
    BigDecimal monthlyPowerCost,
    String supplierName,
    String serialNumber,
    String accountingNumber,

    String invoiceUrl,
    String warrantyCardUrl,
    String remoteConsoleUrl,
    String monitoringUrl,
    String datasheetUrl,

    String notes
) {}
