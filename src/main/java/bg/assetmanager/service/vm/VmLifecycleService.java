package bg.assetmanager.service.vm;

import bg.assetmanager.domain.server.*;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.server.*;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.web.dto.allocation.VmDto;
import bg.assetmanager.web.dto.vm.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * М7 — VM/Container Lifecycle.
 *
 * Управлява преходите на VM статус:
 *   CREATING → ACTIVE      (START)
 *   ACTIVE   → SUSPENDED   (SUSPEND)
 *   SUSPENDED→ ACTIVE      (RESUME)
 *   any      → DELETED     (DELETE)
 *
 * Допълнително:
 *   - Container configuration (само за DOCKER_CONTAINER type)
 *   - Simulated metrics snapshots
 *   - Bulk suspend on server maintenance (triggered by ServerStateService)
 */
@Service
@RequiredArgsConstructor
public class VmLifecycleService {

    private static final int METRICS_DEFAULT_LIMIT = 10;

    private final VirtualMachineRepository vmRepo;
    private final VmStatusTransitionRepository transitionRepo;
    private final ContainerConfigRepository containerConfigRepo;
    private final VmMetricsSnapshotRepository metricsRepo;
    private final AuditService auditService;

    // -------------------------------------------------------
    // Lifecycle transitions
    // -------------------------------------------------------

    /**
     * Allowed transitions:
     *   START  : CREATING → ACTIVE
     *   SUSPEND: ACTIVE   → SUSPENDED
     *   RESUME : SUSPENDED → ACTIVE
     *   DELETE : any (except already DELETED) → DELETED
     */
    @Transactional
    public VmDto applyLifecycleAction(UUID vmId, VmLifecycleRequest req, User actor) {
        requirePermission(actor, "VM_LIFECYCLE");
        VirtualMachine vm = findOrThrow(vmId);

        String action = req.action().toUpperCase();
        VmStatus from = vm.getStatus();
        VmStatus to   = resolveTransition(from, action);

        vm.setStatus(to);
        vm = vmRepo.save(vm);

        recordTransition(vm, from, to, action, actor, req.notes());
        auditService.logChange("VM", vmId.toString(), "LIFECYCLE_" + action, actor, null, false,
            from.name(), to.name());

        return toDto(vm);
    }

    @Transactional(readOnly = true)
    public List<VmTransitionHistoryDto> getTransitionHistory(UUID vmId) {
        findOrThrow(vmId);
        return transitionRepo.findByVmIdOrderByCreatedAtAsc(vmId).stream()
            .map(t -> new VmTransitionHistoryDto(
                t.getId(), t.getFromStatus(), t.getToStatus(),
                t.getTriggerReason(),
                t.getTriggeredBy() != null ? t.getTriggeredBy().getUsername() : "system",
                t.getNotes(), t.getCreatedAt()))
            .toList();
    }

    // -------------------------------------------------------
    // Bulk operations (called by ServerStateService on MAINTENANCE)
    // -------------------------------------------------------

    /**
     * Suspends all ACTIVE VMs on a server when it enters MAINTENANCE.
     * Records a transition entry for each VM with reason MAINTENANCE_SUSPEND.
     */
    @Transactional
    public int bulkSuspendForMaintenance(UUID physicalServerId, User actor) {
        List<VirtualMachine> activeVms = vmRepo.findByPhysicalServerIdAndStatus(
            physicalServerId, VmStatus.ACTIVE);

        for (VirtualMachine vm : activeVms) {
            vm.setStatus(VmStatus.SUSPENDED);
            vmRepo.save(vm);
            recordTransition(vm, VmStatus.ACTIVE, VmStatus.SUSPENDED,
                "MAINTENANCE_SUSPEND", actor, "Auto-suspended due to server maintenance");
        }

        if (!activeVms.isEmpty()) {
            auditService.logEvent("SERVER", physicalServerId.toString(),
                "BULK_VM_SUSPEND", actor, null, false,
                "Suspended " + activeVms.size() + " active VMs for maintenance");
        }
        return activeVms.size();
    }

    // -------------------------------------------------------
    // Container configuration
    // -------------------------------------------------------

    @Transactional
    public ContainerConfigDto setContainerConfig(UUID vmId, SetContainerConfigRequest req, User actor) {
        requirePermission(actor, "VM_EDIT");
        VirtualMachine vm = findOrThrow(vmId);

        if (vm.getType() != VmType.DOCKER_CONTAINER) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Container config is only applicable to DOCKER_CONTAINER type VMs");
        }

        ContainerConfig config = containerConfigRepo.findByVmId(vmId)
            .orElse(ContainerConfig.builder().vm(vm).build());

        config.setImageName(req.imageName());
        if (req.imageTag()       != null) config.setImageTag(req.imageTag());
        if (req.portMappings()   != null) config.setPortMappings(req.portMappings());
        if (req.envVars()        != null) config.setEnvVars(req.envVars());
        if (req.volumes()        != null) config.setVolumes(req.volumes());
        if (req.restartPolicy()  != null) config.setRestartPolicy(req.restartPolicy());
        if (req.networkMode()    != null) config.setNetworkMode(req.networkMode());
        if (req.resourceLimits() != null) config.setResourceLimits(req.resourceLimits());

        config = containerConfigRepo.save(config);
        auditService.logEvent("VM", vmId.toString(), "CONTAINER_CONFIG_SET", actor, null, false,
            req.imageName() + ":" + config.getImageTag());

        return toConfigDto(config);
    }

    @Transactional(readOnly = true)
    public ContainerConfigDto getContainerConfig(UUID vmId) {
        findOrThrow(vmId);
        ContainerConfig config = containerConfigRepo.findByVmId(vmId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "No container config found for VM: " + vmId));
        return toConfigDto(config);
    }

    // -------------------------------------------------------
    // Metrics (simulated — МП: "симулирани данни за целите на демото")
    // -------------------------------------------------------

    /**
     * Generates a simulated metrics snapshot for the VM and persists it.
     * Values fluctuate around 40-70% usage to simulate a realistic workload.
     */
    @Transactional
    public VmMetricsDto generateAndRecordMetrics(UUID vmId, User actor) {
        requirePermission(actor, "VM_METRICS_VIEW");
        VirtualMachine vm = findOrThrow(vmId);

        if (vm.getStatus() != VmStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Metrics are only available for ACTIVE VMs. Current status: " + vm.getStatus());
        }

        Random rnd = new Random();
        VmMetricsSnapshot snapshot = VmMetricsSnapshot.builder()
            .vm(vm)
            .cpuUsagePct(randomPct(rnd, 15, 85))
            .ramUsagePct(randomPct(rnd, 30, 75))
            .diskUsagePct(randomPct(rnd, 20, 60))
            .networkRxMb(randomMb(rnd, 0.1, 50))
            .networkTxMb(randomMb(rnd, 0.1, 20))
            .build();

        snapshot = metricsRepo.save(snapshot);
        return toMetricsDto(snapshot);
    }

    @Transactional(readOnly = true)
    public List<VmMetricsDto> getMetricsHistory(UUID vmId, int limit) {
        findOrThrow(vmId);
        return metricsRepo.findByVmIdOrderByRecordedAtDesc(vmId, PageRequest.of(0, limit))
            .stream().map(this::toMetricsDto).toList();
    }

    // -------------------------------------------------------
    // Helpers
    // -------------------------------------------------------

    private VmStatus resolveTransition(VmStatus from, String action) {
        return switch (action) {
            case "START" -> {
                if (from != VmStatus.CREATING)
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "START requires CREATING status. Current: " + from);
                yield VmStatus.ACTIVE;
            }
            case "SUSPEND" -> {
                if (from != VmStatus.ACTIVE)
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "SUSPEND requires ACTIVE status. Current: " + from);
                yield VmStatus.SUSPENDED;
            }
            case "RESUME" -> {
                if (from != VmStatus.SUSPENDED)
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "RESUME requires SUSPENDED status. Current: " + from);
                yield VmStatus.ACTIVE;
            }
            case "DELETE" -> {
                if (from == VmStatus.DELETED)
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "VM is already DELETED");
                yield VmStatus.DELETED;
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Unknown lifecycle action: " + action + ". Valid: START, SUSPEND, RESUME, DELETE");
        };
    }

    private void recordTransition(VirtualMachine vm, VmStatus from, VmStatus to,
                                   String reason, User actor, String notes) {
        transitionRepo.save(VmStatusTransition.builder()
            .vm(vm)
            .fromStatus(from)
            .toStatus(to)
            .triggerReason(reason)
            .triggeredBy(actor)
            .notes(notes)
            .build());
    }

    private void requirePermission(User actor, String permission) {
        if (!actor.getAllPermissions().contains(permission)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Missing permission: " + permission);
        }
    }

    private VirtualMachine findOrThrow(UUID id) {
        return vmRepo.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "VM not found: " + id));
    }

    private BigDecimal randomPct(Random rnd, double min, double max) {
        double val = min + rnd.nextDouble() * (max - min);
        return BigDecimal.valueOf(val).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal randomMb(Random rnd, double min, double max) {
        double val = min + rnd.nextDouble() * (max - min);
        return BigDecimal.valueOf(val).setScale(2, RoundingMode.HALF_UP);
    }

    // -------------------------------------------------------
    // Mappers
    // -------------------------------------------------------

    private VmDto toDto(VirtualMachine v) {
        return new VmDto(
            v.getId(),
            v.getPhysicalServer().getId(),
            v.getPhysicalServer().getHostname(),
            v.getName(), v.getType(), v.getStatus(),
            v.getVcpuCount(), v.getRamGb(), v.getDiskGb(), v.getVgpuCount(),
            v.getAssignedUser() != null ? v.getAssignedUser().getUsername() : null,
            v.getAssignedProject(),
            v.getPeriodStart(), v.getPeriodEnd(),
            v.getOsImage(), v.getResourceRequestId(),
            v.getNotes(), v.getCreatedAt(), v.getUpdatedAt()
        );
    }

    private ContainerConfigDto toConfigDto(ContainerConfig c) {
        return new ContainerConfigDto(
            c.getId(), c.getImageName(), c.getImageTag(),
            c.getPortMappings(), c.getEnvVars(), c.getVolumes(),
            c.getRestartPolicy(), c.getNetworkMode(), c.getResourceLimits(),
            c.getCreatedAt(), c.getUpdatedAt()
        );
    }

    private VmMetricsDto toMetricsDto(VmMetricsSnapshot s) {
        return new VmMetricsDto(
            s.getId(), s.getCpuUsagePct(), s.getRamUsagePct(),
            s.getDiskUsagePct(), s.getNetworkRxMb(), s.getNetworkTxMb(),
            s.getRecordedAt()
        );
    }
}
