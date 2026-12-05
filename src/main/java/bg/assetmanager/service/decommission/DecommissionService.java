package bg.assetmanager.service.decommission;

import bg.assetmanager.domain.decommission.DecommissionRecord;
import bg.assetmanager.domain.server.*;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.decommission.DecommissionRecordRepository;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.repository.server.VirtualMachineRepository;
import bg.assetmanager.service.lifecycle.ServerStateService;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.service.security.MfaService;
import bg.assetmanager.web.dto.decommission.DecommissionRecordDto;
import bg.assetmanager.web.dto.decommission.DecommissionRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * М11 — Бракуване на физически сървър.
 *
 * Последователност:
 *  1. Проверка на разрешение SERVER_DECOMMISSION
 *  2. TOTP верификация (MFA re-verify — МП изискване)
 *  3. Проверка на VM disposition:
 *     - DELETED  → всички не-DELETED VM се маркират DELETED
 *     - MIGRATED → VM-ите се прехвърлят на targetServer (само ACTIVE/SUSPENDED/CREATING)
 *  4. State Machine: applyEvent(DECOMMISSION, mfaVerified=true)
 *  5. Запис в decommission_records
 */
@Service
@RequiredArgsConstructor
public class DecommissionService {

    private final PhysicalServerRepository serverRepo;
    private final VirtualMachineRepository vmRepo;
    private final DecommissionRecordRepository recordRepo;
    private final ServerStateService stateService;
    private final MfaService mfaService;
    private final AuditService auditService;

    @Transactional
    public DecommissionRecordDto decommission(UUID serverId, DecommissionRequest req, User actor) {
        requirePermission(actor, "SERVER_DECOMMISSION");

        // 1. TOTP — задължителен за DECOMMISSION
        if (req.totpCode() == null || req.totpCode().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "TOTP code required for DECOMMISSION");
        }
        mfaService.verifyTotpOrThrow(actor.getId(), req.totpCode());

        PhysicalServer server = findServerOrThrow(serverId);

        validateDisposition(req);

        // 2. VM disposition
        PhysicalServer targetServer = null;
        int vmsAffected = 0;

        if ("MIGRATED".equals(req.vmDisposition())) {
            targetServer = findServerOrThrow(req.targetServerId());
            if (targetServer.getId().equals(serverId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Target server must be different from the server being decommissioned");
            }
            vmsAffected = migrateVms(server, targetServer, actor);
        } else {
            // DELETED
            vmsAffected = deleteAllVms(server, actor);
        }

        // 3. State Machine DECOMMISSION (mfaVerified=true)
        stateService.applyEvent(serverId, ServerEvent.DECOMMISSION, actor, true,
            "Decommissioned: " + req.reason());

        // 4. Одитен запис
        DecommissionRecord record = DecommissionRecord.builder()
            .server(server)
            .reason(req.reason())
            .vmDisposition(req.vmDisposition())
            .targetServer(targetServer)
            .vmsAffected(vmsAffected)
            .decommissionedBy(actor)
            .mfaVerified(true)
            .notes(req.notes())
            .build();
        record = recordRepo.save(record);

        auditService.logEvent("SERVER", serverId.toString(), "DECOMMISSIONED", actor, null, true,
            String.format("Reason: %s | VMs: %s (%d affected)", req.reason(), req.vmDisposition(), vmsAffected));

        return toDto(record);
    }

    @Transactional(readOnly = true)
    public List<DecommissionRecordDto> getHistory(UUID serverId) {
        findServerOrThrow(serverId);
        return recordRepo.findByServerIdOrderByCreatedAtDesc(serverId)
            .stream().map(this::toDto).toList();
    }

    // -------------------------------------------------------
    // VM operations
    // -------------------------------------------------------

    private int migrateVms(PhysicalServer from, PhysicalServer to, User actor) {
        List<VirtualMachine> vms = vmRepo.findByPhysicalServerId(from.getId()).stream()
            .filter(vm -> vm.getStatus() != VmStatus.DELETED)
            .toList();

        // Check target server has enough free capacity for all VMs being migrated
        checkMigrationCapacity(to, vms);

        for (VirtualMachine vm : vms) {
            VmStatus originalStatus = vm.getStatus();
            vm.setPhysicalServer(to);
            // Migrált VM-ek → SUSPENDED (ръчен старт след миграция)
            if (vm.getStatus() == VmStatus.ACTIVE || vm.getStatus() == VmStatus.CREATING) {
                vm.setStatus(VmStatus.SUSPENDED);
            }
            vmRepo.save(vm);
            auditService.logEvent("VM", vm.getId().toString(), "MIGRATED", actor, null, false,
                String.format("Migrated from %s to %s (was %s)", from.getHostname(),
                    to.getHostname(), originalStatus));
        }
        return vms.size();
    }

    private int deleteAllVms(PhysicalServer server, User actor) {
        List<VirtualMachine> vms = vmRepo.findByPhysicalServerId(server.getId()).stream()
            .filter(vm -> vm.getStatus() != VmStatus.DELETED)
            .toList();

        for (VirtualMachine vm : vms) {
            vm.setStatus(VmStatus.DELETED);
            vmRepo.save(vm);
            auditService.logEvent("VM", vm.getId().toString(), "DELETED", actor, null, false,
                "Deleted due to server decommission: " + server.getHostname());
        }
        return vms.size();
    }

    // -------------------------------------------------------
    // Helpers
    // -------------------------------------------------------

    private void checkMigrationCapacity(PhysicalServer target, List<VirtualMachine> vms) {
        java.math.BigDecimal totalVcpu = vms.stream()
            .map(VirtualMachine::getVcpuCount)
            .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        java.math.BigDecimal totalRam = vms.stream()
            .map(VirtualMachine::getRamGb)
            .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        java.math.BigDecimal totalDisk = vms.stream()
            .map(VirtualMachine::getDiskGb)
            .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);

        if (target.getCpuCores() != null) {
            java.math.BigDecimal usedCpu = vmRepo.sumVcpuByServer(target.getId());
            java.math.BigDecimal available = java.math.BigDecimal.valueOf(target.getCpuCores()).subtract(usedCpu);
            if (totalVcpu.compareTo(available) > 0)
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    String.format("Target server '%s' has insufficient CPU: need %.0f vCPU, only %.0f free",
                        target.getHostname(), totalVcpu, available));
        }
        if (target.getRamGb() != null) {
            java.math.BigDecimal usedRam = vmRepo.sumRamByServer(target.getId());
            java.math.BigDecimal available = java.math.BigDecimal.valueOf(target.getRamGb()).subtract(usedRam);
            if (totalRam.compareTo(available) > 0)
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    String.format("Target server '%s' has insufficient RAM: need %.0f GB, only %.0f GB free",
                        target.getHostname(), totalRam, available));
        }
        if (target.getTotalDiskGb() != null) {
            java.math.BigDecimal usedDisk = vmRepo.sumDiskByServer(target.getId());
            java.math.BigDecimal available = java.math.BigDecimal.valueOf(target.getTotalDiskGb()).subtract(usedDisk);
            if (totalDisk.compareTo(available) > 0)
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    String.format("Target server '%s' has insufficient disk: need %.0f GB, only %.0f GB free",
                        target.getHostname(), totalDisk, available));
        }
    }

    private void requirePermission(User actor, String permission) {
        if (!actor.getAllPermissions().contains(permission)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Missing permission: " + permission);
        }
    }

    private void validateDisposition(DecommissionRequest req) {
        if (!"DELETED".equals(req.vmDisposition()) && !"MIGRATED".equals(req.vmDisposition())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "vmDisposition must be DELETED or MIGRATED");
        }
        if ("MIGRATED".equals(req.vmDisposition()) && req.targetServerId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "targetServerId is required when vmDisposition is MIGRATED");
        }
    }

    private PhysicalServer findServerOrThrow(UUID id) {
        return serverRepo.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Server not found: " + id));
    }

    private DecommissionRecordDto toDto(DecommissionRecord r) {
        return new DecommissionRecordDto(
            r.getId(),
            r.getServer().getId(),
            r.getServer().getHostname(),
            r.getReason(),
            r.getVmDisposition(),
            r.getTargetServer() != null ? r.getTargetServer().getId() : null,
            r.getTargetServer() != null ? r.getTargetServer().getHostname() : null,
            r.getVmsAffected(),
            r.getDecommissionedBy() != null ? r.getDecommissionedBy().getUsername() : null,
            r.isMfaVerified(),
            r.getNotes(),
            r.getCreatedAt()
        );
    }
}
