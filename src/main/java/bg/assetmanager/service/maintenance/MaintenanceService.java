package bg.assetmanager.service.maintenance;

import bg.assetmanager.domain.maintenance.MaintenanceWindow;
import bg.assetmanager.domain.server.*;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.maintenance.MaintenanceWindowRepository;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.repository.server.ServerHardwareHistoryRepository;
import bg.assetmanager.repository.user.UserRepository;
import bg.assetmanager.service.lifecycle.ServerStateService;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.web.dto.maintenance.*;
import bg.assetmanager.web.dto.server.HardwareHistoryDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * М8 + М9 — Maintenance & Hardware Upgrades.
 *
 * М8: Планиране и изпълнение на поддръжка
 *   - schedule: регистрира maintenance window (не се променя статуса)
 *   - startMaintenance: задейства START_MAINTENANCE event → ACTIVE → MAINTENANCE,
 *                        маркира window като IN_PROGRESS
 *   - finishMaintenance: задейства FINISH_MAINTENANCE event → MAINTENANCE → ACTIVE,
 *                         записва findings/actions, маркира window COMPLETED
 *   - cancelMaintenance: анулира window
 *
 * М9: Хардуерни надстройки и гаранции
 *   - recordHardwareUpgrade: вписва в server_hardware_history
 *   - getHardwareHistory: история на хардуерните промени
 *   - getWarrantyAlerts: сървъри с изтичаща/изтекла гаранция
 */
@Service
@RequiredArgsConstructor
public class MaintenanceService {

    private static final int WARRANTY_ALERT_DAYS = 90;

    private final MaintenanceWindowRepository maintenanceRepo;
    private final PhysicalServerRepository serverRepo;
    private final ServerHardwareHistoryRepository hwHistoryRepo;
    private final UserRepository userRepo;
    private final ServerStateService stateService;
    private final AuditService auditService;

    // -------------------------------------------------------
    // М8: Maintenance window management
    // -------------------------------------------------------

    @Transactional
    public MaintenanceWindowDto schedule(UUID serverId, ScheduleMaintenanceRequest req, User actor) {
        requirePermission(actor, "MAINTENANCE_MANAGE");
        PhysicalServer server = findServerOrThrow(serverId);

        validateMaintenanceType(req.maintenanceType());

        User technician = null;
        if (req.technicianId() != null) {
            technician = userRepo.findById(req.technicianId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Technician not found: " + req.technicianId()));
        }

        MaintenanceWindow window = MaintenanceWindow.builder()
            .server(server)
            .maintenanceType(req.maintenanceType())
            .description(req.description())
            .scheduledStart(req.scheduledStart())
            .scheduledEnd(req.scheduledEnd())
            .status("SCHEDULED")
            .technician(technician)
            .externalTicketRef(req.externalTicketRef())
            .createdBy(actor)
            .build();

        window = maintenanceRepo.save(window);
        auditService.logEvent("MAINTENANCE", window.getId().toString(), "SCHEDULED", actor, null, false,
            "Scheduled " + req.maintenanceType() + " for server " + server.getHostname()
            + " at " + req.scheduledStart());

        return toDto(window);
    }

    @Transactional
    public MaintenanceWindowDto startMaintenance(UUID serverId, Long windowId, String notes, User actor) {
        requirePermission(actor, "MAINTENANCE_MANAGE");

        PhysicalServer server = findServerOrThrow(serverId);
        MaintenanceWindow window = findWindowOrThrow(windowId);
        validateWindowBelongsToServer(window, serverId);

        if (!"SCHEDULED".equals(window.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Maintenance window must be SCHEDULED. Current: " + window.getStatus());
        }

        // Trigger State Machine: ACTIVE → MAINTENANCE (auto-suspends VMs)
        stateService.applyEvent(serverId, ServerEvent.START_MAINTENANCE, actor, false,
            notes != null ? notes : "Maintenance started: window #" + windowId);

        window.setStatus("IN_PROGRESS");
        window.setActualStart(Instant.now());
        window = maintenanceRepo.save(window);

        return toDto(window);
    }

    @Transactional
    public MaintenanceWindowDto finishMaintenance(UUID serverId, Long windowId,
                                                   FinishMaintenanceRequest req, User actor) {
        requirePermission(actor, "MAINTENANCE_MANAGE");

        PhysicalServer server = findServerOrThrow(serverId);
        MaintenanceWindow window = findWindowOrThrow(windowId);
        validateWindowBelongsToServer(window, serverId);

        if (!"IN_PROGRESS".equals(window.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Maintenance window must be IN_PROGRESS. Current: " + window.getStatus());
        }

        // Trigger State Machine: MAINTENANCE → ACTIVE
        stateService.applyEvent(serverId, ServerEvent.FINISH_MAINTENANCE, actor, false,
            req.notes() != null ? req.notes() : "Maintenance completed: window #" + windowId);

        window.setStatus("COMPLETED");
        window.setActualEnd(Instant.now());
        if (req.findings()     != null) window.setFindings(req.findings());
        if (req.actionsTaken() != null) window.setActionsTaken(req.actionsTaken());
        window = maintenanceRepo.save(window);

        auditService.logEvent("MAINTENANCE", windowId.toString(), "COMPLETED", actor, null, false,
            "Maintenance completed on " + server.getHostname());

        return toDto(window);
    }

    @Transactional
    public MaintenanceWindowDto cancelMaintenance(UUID serverId, Long windowId, User actor) {
        requirePermission(actor, "MAINTENANCE_MANAGE");

        MaintenanceWindow window = findWindowOrThrow(windowId);
        validateWindowBelongsToServer(window, serverId);

        if ("COMPLETED".equals(window.getStatus()) || "CANCELLED".equals(window.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Cannot cancel a " + window.getStatus() + " maintenance window");
        }

        window.setStatus("CANCELLED");
        window = maintenanceRepo.save(window);
        auditService.logEvent("MAINTENANCE", windowId.toString(), "CANCELLED", actor, null, false, null);
        return toDto(window);
    }

    @Transactional(readOnly = true)
    public List<MaintenanceWindowDto> listForServer(UUID serverId) {
        findServerOrThrow(serverId);
        return maintenanceRepo.findByServerIdOrderByScheduledStartDesc(serverId)
            .stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<MaintenanceWindowDto> listUpcoming(int days) {
        Instant now = Instant.now();
        Instant until = now.plus(days, ChronoUnit.DAYS);
        return maintenanceRepo.findScheduledBetween(now, until)
            .stream().map(this::toDto).toList();
    }

    // -------------------------------------------------------
    // М9: Hardware upgrades & warranty
    // -------------------------------------------------------

    @Transactional
    public HardwareHistoryDto recordHardwareUpgrade(UUID serverId,
                                                     RecordHardwareUpgradeRequest req,
                                                     User actor) {
        requirePermission(actor, "HARDWARE_UPGRADE");
        PhysicalServer server = findServerOrThrow(serverId);

        validateChangeType(req.changeType());

        ServerHardwareHistory entry = ServerHardwareHistory.builder()
            .server(server)
            .changeType(req.changeType())
            .component(req.component())
            .oldValue(req.oldValue())
            .newValue(req.newValue())
            .cost(req.cost())
            .performedBy(actor)
            .performedAt(Instant.now())
            .notes(req.notes())
            .build();

        entry = hwHistoryRepo.save(entry);
        auditService.logEvent("SERVER", serverId.toString(), "HARDWARE_UPGRADE", actor, null, false,
            req.changeType() + " on " + req.component() + ": " + req.oldValue() + " → " + req.newValue());

        return HardwareHistoryDto.from(entry);
    }

    @Transactional(readOnly = true)
    public List<HardwareHistoryDto> getHardwareHistory(UUID serverId) {
        findServerOrThrow(serverId);
        return hwHistoryRepo.findByServerIdOrderByPerformedAtAsc(serverId)
            .stream().map(HardwareHistoryDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<WarrantyAlertDto> getWarrantyAlerts() {
        LocalDate alertDate = LocalDate.now().plusDays(WARRANTY_ALERT_DAYS);
        return serverRepo.findServersWithWarrantyExpiringSoon(alertDate).stream()
            .map(s -> {
                long days = ChronoUnit.DAYS.between(LocalDate.now(), s.getWarrantyExpiryDate());
                return new WarrantyAlertDto(
                    s.getId(), s.getHostname(), s.getInventoryNumber(),
                    s.getWarrantyExpiryDate(), days, days < 0);
            })
            .toList();
    }

    // -------------------------------------------------------
    // Helpers
    // -------------------------------------------------------

    private void validateMaintenanceType(String type) {
        if (!type.equals("PLANNED") && !type.equals("EMERGENCY")
                && !type.equals("UPGRADE") && !type.equals("INSPECTION")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid maintenance type. Valid: PLANNED, EMERGENCY, UPGRADE, INSPECTION");
        }
    }

    private void validateChangeType(String type) {
        if (!type.equals("UPGRADE") && !type.equals("REPAIR")
                && !type.equals("COMPONENT_REPLACED") && !type.equals("INITIAL")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid change type. Valid: UPGRADE, REPAIR, COMPONENT_REPLACED");
        }
    }

    private void validateWindowBelongsToServer(MaintenanceWindow window, UUID serverId) {
        if (!window.getServer().getId().equals(serverId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Maintenance window " + window.getId() + " does not belong to server " + serverId);
        }
    }

    private void requirePermission(User actor, String permission) {
        if (!actor.getAllPermissions().contains(permission)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Missing permission: " + permission);
        }
    }

    private PhysicalServer findServerOrThrow(UUID id) {
        return serverRepo.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Server not found: " + id));
    }

    private MaintenanceWindow findWindowOrThrow(Long id) {
        return maintenanceRepo.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Maintenance window not found: " + id));
    }

    private MaintenanceWindowDto toDto(MaintenanceWindow w) {
        return new MaintenanceWindowDto(
            w.getId(),
            w.getServer().getId(),
            w.getServer().getHostname(),
            w.getMaintenanceType(),
            w.getDescription(),
            w.getScheduledStart(),
            w.getScheduledEnd(),
            w.getActualStart(),
            w.getActualEnd(),
            w.getStatus(),
            w.getTechnician() != null ? w.getTechnician().getUsername() : null,
            w.getExternalTicketRef(),
            w.getFindings(),
            w.getActionsTaken(),
            w.getCreatedBy() != null ? w.getCreatedBy().getUsername() : null,
            w.getCreatedAt(),
            w.getUpdatedAt()
        );
    }
}
