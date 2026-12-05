package bg.assetmanager.web.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record MfaEnableRequest(@NotBlank String totpCode) {}
