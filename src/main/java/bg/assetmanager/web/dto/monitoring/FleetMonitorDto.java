package bg.assetmanager.web.dto.monitoring;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Флотов мониторинг dashboard — агрегирано за всички активни сървъри.
 */
public record FleetMonitorDto(
    int totalServers,
    int activeServers,
    int serversInMaintenance,
    int suspendedServers,

    int totalVms,
    int activeVms,
    int suspendedVms,

    // Средни метрики от всички ACTIVE VM-и с последен snapshot
    BigDecimal fleetAvgCpuPct,
    BigDecimal fleetAvgRamPct,
    BigDecimal fleetAvgDiskPct,

    int vmsWithNoMetrics,       // ACTIVE VM-и без нито един snapshot
    Instant generatedAt,

    List<ServerMonitorDto> servers
) {}
