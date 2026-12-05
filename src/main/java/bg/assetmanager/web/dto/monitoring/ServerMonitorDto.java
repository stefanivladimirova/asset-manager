package bg.assetmanager.web.dto.monitoring;

import bg.assetmanager.domain.server.ServerStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Мониторинг панел за един физически сървър:
 * статус + агрегирани метрики на VM-ите му.
 */
public record ServerMonitorDto(
    UUID serverId,
    String hostname,
    String inventoryNumber,
    ServerStatus status,
    String locationBuilding,
    String locationRoom,

    int totalVms,
    int activeVms,
    int suspendedVms,

    // Средни стойности от последните snapshots на ACTIVE VM-ите
    BigDecimal avgCpuPct,
    BigDecimal avgRamPct,
    BigDecimal avgDiskPct,

    List<VmMonitorDto> vms
) {}
