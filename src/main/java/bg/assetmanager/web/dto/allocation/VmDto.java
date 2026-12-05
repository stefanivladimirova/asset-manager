package bg.assetmanager.web.dto.allocation;

import bg.assetmanager.domain.server.VmStatus;
import bg.assetmanager.domain.server.VmType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record VmDto(
    UUID id,
    UUID physicalServerId,
    String physicalServerHostname,
    String name,
    VmType type,
    VmStatus status,
    BigDecimal vcpuCount,
    BigDecimal ramGb,
    BigDecimal diskGb,
    BigDecimal vgpuCount,
    String assignedUsername,
    String assignedProject,
    LocalDate periodStart,
    LocalDate periodEnd,
    String osImage,
    UUID resourceRequestId,
    String notes,
    Instant createdAt,
    Instant updatedAt
) {}
