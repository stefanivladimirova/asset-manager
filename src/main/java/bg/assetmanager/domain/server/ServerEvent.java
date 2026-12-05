package bg.assetmanager.domain.server;

public enum ServerEvent {
    // Procurement flow
    APPROVE,          // REQUESTED → APPROVED
    ORDER,            // APPROVED  → ORDERED
    DELIVER,          // ORDERED   → DELIVERED
    INSTALL,          // DELIVERED → INSTALLED
    ACTIVATE,         // INSTALLED → ACTIVE

    // Operational
    START_MAINTENANCE,   // ACTIVE → MAINTENANCE
    FINISH_MAINTENANCE,  // MAINTENANCE → ACTIVE
    SUSPEND,             // ACTIVE → SUSPENDED
    RESUME,              // SUSPENDED → ACTIVE

    // End of life
    DECOMMISSION         // ACTIVE | SUSPENDED → DECOMMISSIONED  (MFA required)
}
