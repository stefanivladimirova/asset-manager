package bg.assetmanager.web.dto.server;

import bg.assetmanager.domain.server.ServerEvent;
import jakarta.validation.constraints.NotNull;

/**
 * Заявка за промяна на статус на сървър чрез State Machine.
 */
public record ServerTransitionRequest(
    @NotNull ServerEvent event,
    String notes,
    // TOTP код — изискван само за MFA операции (DECOMMISSION)
    String totpCode
) {}
