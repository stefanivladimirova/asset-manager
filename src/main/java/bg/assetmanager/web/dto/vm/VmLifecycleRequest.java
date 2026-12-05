package bg.assetmanager.web.dto.vm;

import jakarta.validation.constraints.NotBlank;

public record VmLifecycleRequest(
    @NotBlank String action,   // START, STOP, SUSPEND, RESUME, DELETE
    String notes
) {}
