package bg.assetmanager.web.controller;

import bg.assetmanager.service.monitoring.MonitoringService;
import bg.assetmanager.web.dto.monitoring.FleetMonitorDto;
import bg.assetmanager.web.dto.monitoring.ServerMonitorDto;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/monitoring")
@RequiredArgsConstructor
public class MonitoringController {

    private final MonitoringService monitoringService;

    /**
     * Флотов dashboard — агрегирани метрики за всички сървъри и VM.
     * GET /monitoring/fleet
     */
    @GetMapping("/fleet")
    @PreAuthorize("hasAuthority('VM_METRICS_VIEW')")
    public FleetMonitorDto fleetDashboard() {
        return monitoringService.getFleetDashboard();
    }

    /**
     * Dashboard за един сървър.
     * GET /monitoring/servers/{id}
     */
    @GetMapping("/servers/{id}")
    @PreAuthorize("hasAuthority('VM_METRICS_VIEW')")
    public ServerMonitorDto serverDashboard(@PathVariable UUID id) {
        return monitoringService.getServerDashboard(id);
    }

    /**
     * Генерира нови симулирани snapshots за всички ACTIVE VM (демо endpoint).
     * POST /monitoring/fleet/refresh
     */
    @PostMapping("/fleet/refresh")
    @PreAuthorize("hasAuthority('VM_METRICS_VIEW')")
    public Map<String, Integer> refreshMetrics() {
        int count = monitoringService.refreshAllMetrics();
        return Map.of("snapshotsGenerated", count);
    }
}
