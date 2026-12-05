package bg.assetmanager.web.dto.allocation;

import bg.assetmanager.domain.server.VmType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CreateVmRequest(
    @NotNull UUID physicalServerId,
    @NotBlank String name,
    @NotNull VmType type,
    @NotNull @DecimalMin("0.5") BigDecimal vcpuCount,
    @NotNull @DecimalMin("0.5") BigDecimal ramGb,
    @NotNull @DecimalMin("1.0") BigDecimal diskGb,
    BigDecimal vgpuCount,
    UUID assignedUserId,
    String assignedProject,
    LocalDate periodStart,
    LocalDate periodEnd,
    String osImage,
    UUID resourceRequestId,
    String notes
) {}
