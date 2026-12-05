package bg.assetmanager.web.dto.procurement;

import jakarta.validation.constraints.NotNull;

public record PurchaseApprovalRequest(
    @NotNull PurchaseApprovalAction action,
    String reason,
    String totpCode
) {
    public enum PurchaseApprovalAction {
        SUBMIT_FOR_DEPT,
        DEPT_APPROVE,
        DEPT_REJECT,
        SUBMIT_FOR_FINANCE,
        FINANCE_APPROVE,
        FINANCE_REJECT,
        MARK_ORDERED
    }
}
