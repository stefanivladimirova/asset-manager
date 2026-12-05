package bg.assetmanager.domain.procurement;

public enum PurchaseOrderStatus {
    DRAFT,
    PENDING_DEPT_APPROVAL,
    DEPT_APPROVED,
    PENDING_FINANCE_APPROVAL,
    FINANCE_APPROVED,
    REJECTED,
    ORDERED
}
