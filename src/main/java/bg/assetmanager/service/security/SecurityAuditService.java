package bg.assetmanager.service.security;

import bg.assetmanager.domain.audit.AuditLog;
import bg.assetmanager.repository.audit.AuditLogRepository;
import bg.assetmanager.web.dto.security.AuditEventDto;
import bg.assetmanager.web.dto.security.SecurityAuditReportDto;
import bg.assetmanager.web.dto.security.SuspiciousEventDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SecurityAuditService {

    private final AuditLogRepository auditRepo;

    @Transactional(readOnly = true)
    public SecurityAuditReportDto generateReport(int periodDays) {
        Instant now  = Instant.now();
        Instant from = now.minus(periodDays, ChronoUnit.DAYS);
        Instant last24h = now.minus(1, ChronoUnit.DAYS);

        long totalFailures   = auditRepo.countByAction("LOGIN_FAILURE");
        long failuresLast24h = auditRepo.countByActionAndCreatedAtAfter("LOGIN_FAILURE", last24h);

        List<Map<String, Object>> topIps = auditRepo.countByIpSince("LOGIN_FAILURE", from).stream()
            .limit(10)
            .map(row -> Map.<String, Object>of("ip", row[0] != null ? row[0] : "unknown", "count", row[1]))
            .toList();

        long totalDecom    = auditRepo.countByAction("DECOMMISSIONED");
        long decomWithMfa  = auditRepo.findTop20ByActionOrderByCreatedAtDesc("DECOMMISSIONED").stream()
            .filter(AuditLog::isMfaVerified).count();

        long financeWithMfa = auditRepo.findTop20ByActionOrderByCreatedAtDesc("STATUS_CHANGE").stream()
            .filter(AuditLog::isMfaVerified).count();

        long privileged = auditRepo.countByAction("DECOMMISSIONED")
            + auditRepo.countByActionAndCreatedAtAfter("STATUS_CHANGE", from);

        List<SuspiciousEventDto> suspicious = auditRepo
            .findTop20ByActionOrderByCreatedAtDesc("LOGIN_FAILURE").stream()
            .map(this::toSuspiciousDto)
            .toList();

        return new SecurityAuditReportDto(
            from, now, now,
            totalFailures, failuresLast24h, topIps,
            totalDecom, decomWithMfa, financeWithMfa,
            privileged,
            suspicious
        );
    }

    @Transactional(readOnly = true)
    public Page<AuditEventDto> listEvents(int periodDays, String entityType, String action, Pageable pageable) {
        Instant from = Instant.now().minus(periodDays, ChronoUnit.DAYS);
        return auditRepo.findFiltered(from, entityType, action, pageable)
            .map(AuditEventDto::from);
    }

    private SuspiciousEventDto toSuspiciousDto(AuditLog log) {
        return new SuspiciousEventDto(
            log.getId(),
            log.getAction(),
            log.getEntityType(),
            log.getEntityId(),
            log.getPerformedBy() != null ? log.getPerformedBy().toString() : null,
            log.getIpAddress(),
            log.isMfaVerified(),
            log.getDescription(),
            log.getCreatedAt()
        );
    }
}

