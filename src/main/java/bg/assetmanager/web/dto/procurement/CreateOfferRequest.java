package bg.assetmanager.web.dto.procurement;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CreateOfferRequest(
    UUID resourceRequestId,
    @NotNull Long supplierId,
    @NotBlank String productName,
    String manufacturer,
    String model,
    String specs,
    @NotNull @Positive BigDecimal unitPriceExclVat,
    BigDecimal vatRate,
    Integer deliveryPhase,
    String phaseDescription,
    LocalDate offerValidUntil,
    String offerPdfUrl,
    String productUrl,
    String notes
) {}
