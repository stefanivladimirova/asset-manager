package bg.assetmanager.web.dto.allocation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record GrantAccessRequest(
    @NotNull UUID userId,
    @NotBlank String accessRole   // OWNER, OPERATOR, VIEWER
) {}
