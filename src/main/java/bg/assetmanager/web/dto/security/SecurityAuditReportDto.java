package bg.assetmanager.web.dto.security;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * МП — Обобщен security audit отчет.
 */
public record SecurityAuditReportDto(
    // Период на отчета
    Instant from,
    Instant to,
    Instant generatedAt,

    // Brute-force / login stats
    long totalLoginFailures,
    long loginFailuresLast24h,
    List<Map<String, Object>> topFailureIps,   // [{ip, count}]

    // MFA coverage
    long totalDecommissionEvents,
    long decommissionWithMfa,
    long financeApprovalsWithMfa,

    // Privileged operations
    long totalPrivilegedOps,   // DECOMMISSIONED + FINANCE_APPROVE + ORDER_APPROVE

    // Recent suspicious events
    List<SuspiciousEventDto> recentSuspiciousEvents
) {}
