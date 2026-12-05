package bg.assetmanager.web.dto.procurement;

import bg.assetmanager.domain.procurement.PurchaseOrderStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PurchaseOrderDto(
    UUID id,
    UUID resourceRequestId,
    Long selectedOfferId,
    String selectedOfferProductName,
    String selectedSupplierName,
    PurchaseOrderStatus status,
    String selectionRationale,
    LocalDate expectedDeliveryDate,
    BigDecimal totalPriceExclVat,
    String budgetLine,
    String approvalHistory,
    String reportPdfUrl,
    String orderReference,
    String notes,
    String createdByUsername,
    Instant createdAt,
    Instant updatedAt
) {}
