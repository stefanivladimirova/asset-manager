package bg.assetmanager.web.controller;

import bg.assetmanager.service.security.SecurityAuditService;
import bg.assetmanager.web.dto.security.AuditEventDto;
import bg.assetmanager.web.dto.security.SecurityAuditReportDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/security")
@RequiredArgsConstructor
public class SecurityController {

    private final SecurityAuditService securityAuditService;

    @GetMapping("/audit")
    @PreAuthorize("hasAuthority('AUDIT_VIEW')")
    public SecurityAuditReportDto getAuditReport(
            @RequestParam(defaultValue = "30") int days) {
        return securityAuditService.generateReport(days);
    }

    @GetMapping("/audit/events")
    @PreAuthorize("hasAuthority('AUDIT_VIEW')")
    public Page<AuditEventDto> getAuditEvents(
            @RequestParam(defaultValue = "30") int days,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String action,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return securityAuditService.listEvents(days, entityType, action, PageRequest.of(page, size));
    }
}

