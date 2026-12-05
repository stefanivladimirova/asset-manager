package bg.assetmanager.web.dto.decommission;

import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

/**
 * Заявка за бракуване.
 *
 * vmDisposition: DELETED (всички VM се изтриват) | MIGRATED (прехвърлят се на targetServerId)
 * totpCode: задължителен — DECOMMISSION изисква MFA re-verification (МП изискване)
 */
public record DecommissionRequest(
    @NotBlank String reason,
    @NotBlank String vmDisposition,     // DELETED | MIGRATED
    UUID targetServerId,                // задължителен при MIGRATED
    String notes,
    @NotBlank String totpCode
) {}
