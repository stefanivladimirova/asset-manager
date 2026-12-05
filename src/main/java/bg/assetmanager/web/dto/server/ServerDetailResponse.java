package bg.assetmanager.web.dto.server;

import bg.assetmanager.domain.server.ServerStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Пълен изглед на физически сървър — използва се при GET /servers/{id}.
 * Включва динамично изчислена амортизация (не се съхранява в БД).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ServerDetailResponse(
    UUID id,
    String hostname,
    String inventoryNumber,
    String accountingNumber,
    String serialNumber,
    ServerStatus status,

    // Технически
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

    // Динамична амортизация (изчислена при зареждане)
    BigDecimal annualDepreciation,
    BigDecimal currentBookValue,
    boolean warrantyExpired,

    // Документи
    String invoiceUrl,
    String warrantyCardUrl,
    String remoteConsoleUrl,
    String monitoringUrl,
    String datasheetUrl,
    String pictureUrl,

    String notes,
    Instant createdAt,
    Instant updatedAt
) {}
