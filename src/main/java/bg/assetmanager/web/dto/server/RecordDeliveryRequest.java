package bg.assetmanager.web.dto.server;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Заявка за регистриране на доставка (ORDERED → DELIVERED).
 * Задължителни: serialNumber, purchaseDate; inventoryNumber се генерира автоматично.
 */
public record RecordDeliveryRequest(
    @NotBlank String serialNumber,
    String accountingNumber,
    @NotNull LocalDate purchaseDate,
    LocalDate warrantyExpiryDate,
    BigDecimal purchasePriceExclVat,
    Integer usefulLifeYears,
    String supplierName,

    // Характеристики (могат вече да са попълнени при CREATE)
    String manufacturer,
    String model,
    String cpuSpecs,
    Integer ramGb,
    String diskSpecs,
    String gpuSpecs,
    String psuSpecs,

    // Местоположение при доставка
    String locationBuilding,
    String locationRoom,

    // Документи
    List<DocumentAttachment> documents,

    String notes
) {
    public record DocumentAttachment(
        @NotBlank String docType,
        @NotBlank String fileUrl,
        String description
    ) {}
}
