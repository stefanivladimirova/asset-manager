package bg.assetmanager.web.dto.procurement;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CreatePurchaseOrderRequest(
    @NotNull UUID resourceRequestId,
    @NotNull Long selectedOfferId,
    String selectionRationale,
    LocalDate expectedDeliveryDate,
    BigDecimal totalPriceExclVat,
    String budgetLine,
    String orderReference,
    String notes
) {}
