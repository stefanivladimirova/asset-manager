package bg.assetmanager.web.controller;

import bg.assetmanager.domain.user.User;
import bg.assetmanager.service.maintenance.MaintenanceService;
import bg.assetmanager.web.dto.maintenance.*;
import bg.assetmanager.web.dto.server.HardwareHistoryDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class MaintenanceController {

    private final MaintenanceService maintenanceService;

    // -------------------------------------------------------
    // М8: Maintenance windows
    // -------------------------------------------------------

    @PostMapping("/servers/{serverId}/maintenance")
    @ResponseStatus(HttpStatus.CREATED)
    public MaintenanceWindowDto schedule(
            @PathVariable UUID serverId,
            @Valid @RequestBody ScheduleMaintenanceRequest req,
            @AuthenticationPrincipal User actor) {
        return maintenanceService.schedule(serverId, req, actor);
    }

    @GetMapping("/servers/{serverId}/maintenance")
    public List<MaintenanceWindowDto> listForServer(
            @PathVariable UUID serverId) {
        return maintenanceService.listForServer(serverId);
    }

    @PostMapping("/servers/{serverId}/maintenance/{windowId}/start")
    public MaintenanceWindowDto startMaintenance(
            @PathVariable UUID serverId,
            @PathVariable Long windowId,
            @RequestParam(required = false) String notes,
            @AuthenticationPrincipal User actor) {
        return maintenanceService.startMaintenance(serverId, windowId, notes, actor);
    }

    @PostMapping("/servers/{serverId}/maintenance/{windowId}/finish")
    public MaintenanceWindowDto finishMaintenance(
            @PathVariable UUID serverId,
            @PathVariable Long windowId,
            @Valid @RequestBody FinishMaintenanceRequest req,
            @AuthenticationPrincipal User actor) {
        return maintenanceService.finishMaintenance(serverId, windowId, req, actor);
    }

    @PostMapping("/servers/{serverId}/maintenance/{windowId}/cancel")
    public MaintenanceWindowDto cancelMaintenance(
            @PathVariable UUID serverId,
            @PathVariable Long windowId,
            @AuthenticationPrincipal User actor) {
        return maintenanceService.cancelMaintenance(serverId, windowId, actor);
    }

    @GetMapping("/maintenance/upcoming")
    public List<MaintenanceWindowDto> upcoming(
            @RequestParam(defaultValue = "14") int days) {
        return maintenanceService.listUpcoming(days);
    }

    // -------------------------------------------------------
    // М9: Hardware upgrades
    // -------------------------------------------------------

    @PostMapping("/servers/{serverId}/hardware-upgrades")
    @ResponseStatus(HttpStatus.CREATED)
    public HardwareHistoryDto recordUpgrade(
            @PathVariable UUID serverId,
            @Valid @RequestBody RecordHardwareUpgradeRequest req,
            @AuthenticationPrincipal User actor) {
        return maintenanceService.recordHardwareUpgrade(serverId, req, actor);
    }

    // -------------------------------------------------------
    // М9: Warranty alerts
    // -------------------------------------------------------

    @GetMapping("/servers/warranty-alerts")
    public List<WarrantyAlertDto> warrantyAlerts() {
        return maintenanceService.getWarrantyAlerts();
    }
}
