package bg.assetmanager.web.dto.request;

import bg.assetmanager.domain.request.RequestPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;

public record CreateRequestDto(
    @NotBlank String purpose,
    String department,
    @Positive Integer requiredCpu,
    @Positive Integer requiredRamGb,
    @Positive Integer requiredDiskGb,
    @Positive Integer expectedUsers,
    RequestPriority priority,
    String justification,
    LocalDate periodStart,
    LocalDate periodEnd
) {}
