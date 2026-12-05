package bg.assetmanager.web.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record MfaLoginRequest(
    @NotNull UUID userId,
    @NotBlank String totpCode
) {}
