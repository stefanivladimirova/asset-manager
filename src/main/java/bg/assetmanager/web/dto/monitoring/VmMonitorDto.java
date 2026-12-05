package bg.assetmanager.web.dto.monitoring;

import bg.assetmanager.domain.server.VmStatus;
import bg.assetmanager.web.dto.vm.VmMetricsDto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Статус на един VM с последния му metrics snapshot.
 */
public record VmMonitorDto(
    UUID vmId,
    String vmName,
    VmStatus status,
    String assignedUser,
    String assignedProject,

    // Latest metrics — null ако няма snapshot
    BigDecimal cpuUsagePct,
    BigDecimal ramUsagePct,
    BigDecimal diskUsagePct,
    BigDecimal networkRxMb,
    BigDecimal networkTxMb,
    Instant metricsRecordedAt
) {}
