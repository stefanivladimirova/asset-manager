package bg.assetmanager.web.dto.procurement;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record OfferDto(
    Long id,
    UUID resourceRequestId,
    Long supplierId,
    String supplierName,
    String productName,
    String manufacturer,
    String model,
    String specs,
    BigDecimal unitPriceExclVat,
    BigDecimal vatRate,
    BigDecimal totalPriceInclVat,
    Integer deliveryPhase,
    String phaseDescription,
    LocalDate offerValidUntil,
    boolean offerExpired,
    String offerPdfUrl,
    String productUrl,
    boolean preferred,
    String notes,
    Instant createdAt
) {}
