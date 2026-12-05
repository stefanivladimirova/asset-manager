package bg.assetmanager.web.dto.vm;

import java.math.BigDecimal;
import java.time.Instant;

public record VmMetricsDto(
    Long id,
    BigDecimal cpuUsagePct,
    BigDecimal ramUsagePct,
    BigDecimal diskUsagePct,
    BigDecimal networkRxMb,
    BigDecimal networkTxMb,
    Instant recordedAt
) {}
