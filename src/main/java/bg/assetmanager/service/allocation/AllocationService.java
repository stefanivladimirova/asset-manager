package bg.assetmanager.service.allocation;

import bg.assetmanager.domain.allocation.ResourceQuota;
import bg.assetmanager.domain.allocation.VmAccessGrant;
import bg.assetmanager.domain.server.*;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.allocation.ResourceQuotaRepository;
import bg.assetmanager.repository.allocation.VmAccessGrantRepository;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.repository.server.VirtualMachineRepository;
import bg.assetmanager.repository.user.UserRepository;
import bg.assetmanager.service.request.ResourceRequestService;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.web.dto.allocation.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * М5 — Resource Allocation & Access.
 *
 * Управлява жизнения цикъл на VM/контейнери:
 *  - Създаване с проверка на квоти
 *  - Преназначаване
 *  - Управление на достъп (OWNER / OPERATOR / VIEWER)
 *  - Квоти по потребител / проект
 */
@Service
@RequiredArgsConstructor
public class AllocationService {

    private final VirtualMachineRepository vmRepo;
    private final PhysicalServerRepository serverRepo;
    private final UserRepository userRepo;
    private final ResourceQuotaRepository quotaRepo;
    private final VmAccessGrantRepository grantRepo;
    private final AuditService auditService;
    private final ResourceRequestService requestService;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    // -------------------------------------------------------
    // VM CRUD
    // -------------------------------------------------------

    @Transactional
    public VmDto createVm(CreateVmRequest req, User actor) {
        requirePermission(actor, "VM_CREATE");

        PhysicalServer server = serverRepo.findById(req.physicalServerId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Physical server not found: " + req.physicalServerId()));

        if (server.getStatus() != ServerStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Physical server must be ACTIVE to allocate VMs. Current status: " + server.getStatus());
        }

        checkServerCapacity(server, req.vcpuCount(), req.ramGb(), req.diskGb());

        // Quota check for the assigned user
        User assignedUser = null;
        if (req.assignedUserId() != null) {
            assignedUser = userRepo.findById(req.assignedUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "User not found: " + req.assignedUserId()));
            checkUserQuota(assignedUser, req.vcpuCount(), req.ramGb(), req.diskGb());
        }

        // Quota check for the assigned project
        if (req.assignedProject() != null) {
            checkProjectQuota(req.assignedProject(), req.vcpuCount(), req.ramGb(), req.diskGb());
        }

        VirtualMachine vm = VirtualMachine.builder()
            .physicalServer(server)
            .name(req.name())
            .type(req.type())
            .status(VmStatus.CREATING)
            .vcpuCount(req.vcpuCount())
            .ramGb(req.ramGb())
            .diskGb(req.diskGb())
            .vgpuCount(req.vgpuCount())
            .assignedUser(assignedUser)
            .assignedProject(req.assignedProject())
            .periodStart(req.periodStart())
            .periodEnd(req.periodEnd())
            .osImage(req.osImage())
            .resourceRequestId(req.resourceRequestId())
            .notes(req.notes())
            .build();

        vm = vmRepo.save(vm);

        // Auto-grant OWNER access to the assigned user
        if (assignedUser != null) {
            grantAccess(vm, assignedUser, "OWNER", actor);
        }

        // Mark the originating request as FULFILLED
        if (req.resourceRequestId() != null) {
            requestService.fulfillRequest(req.resourceRequestId());
        }

        auditService.logEvent("VM", vm.getId().toString(), "CREATE", actor, null, false,
            "VM created on server " + server.getHostname() + ": " + vm.getName());

        return toDto(vm);
    }

    @Transactional(readOnly = true)
    public Page<VmDto> listVms(UUID physicalServerId, VmStatus status, Pageable pageable) {
        if (physicalServerId != null && status != null) {
            return vmRepo.findByPhysicalServerIdAndStatus(physicalServerId, status, pageable).map(this::toDto);
        }
        if (physicalServerId != null) {
            return vmRepo.findByPhysicalServerId(physicalServerId, pageable).map(this::toDto);
        }
        if (status != null) {
            return vmRepo.findByStatus(status, pageable).map(this::toDto);
        }
        return vmRepo.findAll(pageable).map(this::toDto);
    }

    @Transactional(readOnly = true)
    public List<VmDto> listMyVms(User actor) {
        return vmRepo.findByAssignedUserId(actor.getId()).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public VmDto getVm(UUID id) {
        return toDto(findVmOrThrow(id));
    }

    @Transactional
    public VmDto updateVm(UUID id, UpdateVmRequest req, User actor) {
        requirePermission(actor, "VM_EDIT");
        VirtualMachine vm = findVmOrThrow(id);

        // If resizing resources and assigned to user, re-check quota (excluding current VM)
        if (req.assignedUserId() != null || req.vcpuCount() != null || req.ramGb() != null) {
            UUID targetUserId = req.assignedUserId() != null
                ? req.assignedUserId()
                : (vm.getAssignedUser() != null ? vm.getAssignedUser().getId() : null);

            if (targetUserId != null) {
                BigDecimal newVcpu  = req.vcpuCount() != null ? req.vcpuCount()  : vm.getVcpuCount();
                BigDecimal newRam   = req.ramGb()     != null ? req.ramGb()      : vm.getRamGb();
                BigDecimal newDisk  = req.diskGb()    != null ? req.diskGb()     : vm.getDiskGb();
                // Subtract current VM's usage before checking (it will be replaced)
                checkUserQuotaExcluding(targetUserId, newVcpu, newRam, newDisk, vm.getId());
            }
        }

        if (req.name()          != null) vm.setName(req.name());
        if (req.vcpuCount()     != null) vm.setVcpuCount(req.vcpuCount());
        if (req.ramGb()         != null) vm.setRamGb(req.ramGb());
        if (req.diskGb()        != null) vm.setDiskGb(req.diskGb());
        if (req.vgpuCount()     != null) vm.setVgpuCount(req.vgpuCount());
        if (req.assignedProject() != null) vm.setAssignedProject(req.assignedProject());
        if (req.periodStart()   != null) vm.setPeriodStart(req.periodStart());
        if (req.periodEnd()     != null) vm.setPeriodEnd(req.periodEnd());
        if (req.osImage()       != null) vm.setOsImage(req.osImage());
        if (req.notes()         != null) vm.setNotes(req.notes());

        if (req.assignedUserId() != null) {
            User newUser = userRepo.findById(req.assignedUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "User not found: " + req.assignedUserId()));
            vm.setAssignedUser(newUser);
            grantAccess(vm, newUser, "OWNER", actor);
        }

        vm = vmRepo.save(vm);
        auditService.logEvent("VM", id.toString(), "UPDATE", actor, null, false, null);
        return toDto(vm);
    }

    @Transactional
    public void deleteVm(UUID id, User actor) {
        requirePermission(actor, "VM_DELETE");
        VirtualMachine vm = findVmOrThrow(id);
        vm.setStatus(VmStatus.DELETED);
        vmRepo.save(vm);
        auditService.logEvent("VM", id.toString(), "DELETE", actor, null, false,
            "VM soft-deleted: " + vm.getName());
    }

    @Transactional
    public int resumeAllVms(UUID serverId, User actor) {
        requirePermission(actor, "VM_LIFECYCLE");
        serverRepo.findById(serverId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Server not found: " + serverId));
        int resumed = vmRepo.bulkUpdateStatus(serverId, VmStatus.SUSPENDED, VmStatus.ACTIVE);
        if (resumed > 0) {
            auditService.logEvent("SERVER", serverId.toString(), "VMS_BULK_RESUMED", actor, null, false,
                String.format("Manually resumed %d suspended VM(s)", resumed));
        }
        return resumed;
    }

    // -------------------------------------------------------
    // ACCESS GRANTS
    // -------------------------------------------------------

    @Transactional
    public VmAccessGrantDto grantVmAccess(UUID vmId, GrantAccessRequest req, User actor) {
        requirePermission(actor, "VM_ACCESS_MANAGE");

        VirtualMachine vm = findVmOrThrow(vmId);
        User target = userRepo.findById(req.userId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "User not found: " + req.userId()));

        validateAccessRole(req.accessRole());

        // Upsert — if grant already exists, update role
        Optional<VmAccessGrant> existing = grantRepo.findByVmIdAndUserId(vmId, req.userId());
        VmAccessGrant grant;
        if (existing.isPresent()) {
            grant = existing.get();
            grant.setAccessRole(req.accessRole());
            grant = grantRepo.save(grant);
        } else {
            grant = grantAccess(vm, target, req.accessRole(), actor);
        }

        auditService.logEvent("VM_ACCESS", vmId.toString(), "GRANT", actor, null, false,
            target.getUsername() + " granted " + req.accessRole());
        return toGrantDto(grant);
    }

    @Transactional
    public void revokeVmAccess(UUID vmId, UUID userId, User actor) {
        requirePermission(actor, "VM_ACCESS_MANAGE");
        findVmOrThrow(vmId);
        grantRepo.deleteByVmIdAndUserId(vmId, userId);
        auditService.logEvent("VM_ACCESS", vmId.toString(), "REVOKE", actor, null, false,
            "Access revoked for user " + userId);
    }

    @Transactional(readOnly = true)
    public List<VmAccessGrantDto> listVmAccess(UUID vmId) {
        findVmOrThrow(vmId);
        return grantRepo.findByVmId(vmId).stream().map(this::toGrantDto).toList();
    }

    // -------------------------------------------------------
    // QUOTAS
    // -------------------------------------------------------

    @Transactional
    public QuotaDto setQuota(SetQuotaRequest req, User actor) {
        requirePermission(actor, "QUOTA_MANAGE");

        if (req.userId() == null && req.projectName() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Either userId or projectName must be provided");
        }
        if (req.userId() != null && req.projectName() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Only one of userId or projectName can be set");
        }

        ResourceQuota quota;
        String targetName;

        if (req.userId() != null) {
            User user = userRepo.findById(req.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "User not found: " + req.userId()));
            quota = quotaRepo.findByUserId(req.userId()).orElse(
                ResourceQuota.builder().user(user).build());
            targetName = user.getUsername();
        } else {
            quota = quotaRepo.findByProjectName(req.projectName()).orElse(
                ResourceQuota.builder().projectName(req.projectName()).build());
            targetName = req.projectName();
        }

        quota.setMaxVcpu(req.maxVcpu());
        quota.setMaxRamGb(req.maxRamGb());
        quota.setMaxDiskGb(req.maxDiskGb());
        quota.setMaxVgpu(req.maxVgpu());
        quota.setNotes(req.notes());
        quota = quotaRepo.save(quota);

        auditService.logEvent("QUOTA", quota.getId().toString(), "SET", actor, null, false,
            "Quota set for " + targetName);

        return toQuotaDto(quota);
    }

    @Transactional(readOnly = true)
    public QuotaDto getQuotaForUser(UUID userId) {
        ResourceQuota quota = quotaRepo.findByUserId(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "No quota configured for user: " + userId));
        return toQuotaDto(quota);
    }

    @Transactional(readOnly = true)
    public QuotaDto getQuotaForProject(String project) {
        ResourceQuota quota = quotaRepo.findByProjectName(project)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "No quota configured for project: " + project));
        return toQuotaDto(quota);
    }

    // -------------------------------------------------------
    // Quota enforcement helpers
    // -------------------------------------------------------

    private void checkUserQuota(User user, BigDecimal vcpu, BigDecimal ram, BigDecimal disk) {
        quotaRepo.findByUserId(user.getId()).ifPresent(quota -> {
            BigDecimal usedVcpu  = quotaRepo.sumVcpuByUser(user.getId());
            BigDecimal usedRam   = quotaRepo.sumRamByUser(user.getId());
            BigDecimal usedDisk  = quotaRepo.sumDiskByUser(user.getId());

            if (quota.getMaxVcpu()  != null && usedVcpu.add(vcpu).compareTo(quota.getMaxVcpu())   > 0)
                throw quotaExceeded("vCPU",  usedVcpu.add(vcpu),  quota.getMaxVcpu());
            if (quota.getMaxRamGb() != null && usedRam.add(ram).compareTo(quota.getMaxRamGb())    > 0)
                throw quotaExceeded("RAM",   usedRam.add(ram),    quota.getMaxRamGb());
            if (quota.getMaxDiskGb() != null && usedDisk.add(disk).compareTo(quota.getMaxDiskGb()) > 0)
                throw quotaExceeded("Disk",  usedDisk.add(disk),  quota.getMaxDiskGb());
        });
    }

    private void checkUserQuotaExcluding(UUID userId, BigDecimal vcpu, BigDecimal ram,
                                          BigDecimal disk, UUID excludeVmId) {
        quotaRepo.findByUserId(userId).ifPresent(quota -> {
            // Current usage minus the VM being updated
            VirtualMachine existing = findVmOrThrow(excludeVmId);
            BigDecimal usedVcpu  = quotaRepo.sumVcpuByUser(userId).subtract(existing.getVcpuCount());
            BigDecimal usedRam   = quotaRepo.sumRamByUser(userId).subtract(existing.getRamGb());
            BigDecimal usedDisk  = quotaRepo.sumDiskByUser(userId).subtract(existing.getDiskGb());

            if (quota.getMaxVcpu()   != null && usedVcpu.add(vcpu).compareTo(quota.getMaxVcpu())   > 0)
                throw quotaExceeded("vCPU",  usedVcpu.add(vcpu),  quota.getMaxVcpu());
            if (quota.getMaxRamGb()  != null && usedRam.add(ram).compareTo(quota.getMaxRamGb())    > 0)
                throw quotaExceeded("RAM",   usedRam.add(ram),    quota.getMaxRamGb());
            if (quota.getMaxDiskGb() != null && usedDisk.add(disk).compareTo(quota.getMaxDiskGb()) > 0)
                throw quotaExceeded("Disk",  usedDisk.add(disk),  quota.getMaxDiskGb());
        });
    }

    private void checkProjectQuota(String project, BigDecimal vcpu, BigDecimal ram, BigDecimal disk) {
        quotaRepo.findByProjectName(project).ifPresent(quota -> {
            BigDecimal usedVcpu  = quotaRepo.sumVcpuByProject(project);
            BigDecimal usedRam   = quotaRepo.sumRamByProject(project);
            BigDecimal usedDisk  = quotaRepo.sumDiskByProject(project);

            if (quota.getMaxVcpu()   != null && usedVcpu.add(vcpu).compareTo(quota.getMaxVcpu())   > 0)
                throw quotaExceeded("vCPU",  usedVcpu.add(vcpu),  quota.getMaxVcpu());
            if (quota.getMaxRamGb()  != null && usedRam.add(ram).compareTo(quota.getMaxRamGb())    > 0)
                throw quotaExceeded("RAM",   usedRam.add(ram),    quota.getMaxRamGb());
            if (quota.getMaxDiskGb() != null && usedDisk.add(disk).compareTo(quota.getMaxDiskGb()) > 0)
                throw quotaExceeded("Disk",  usedDisk.add(disk),  quota.getMaxDiskGb());
        });
    }

    private void checkServerCapacity(bg.assetmanager.domain.server.PhysicalServer server,
                                      BigDecimal vcpu, BigDecimal ram, BigDecimal disk) {
        if (server.getCpuCores() != null) {
            BigDecimal used = vmRepo.sumVcpuByServer(server.getId());
            if (used.add(vcpu).compareTo(BigDecimal.valueOf(server.getCpuCores())) > 0)
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Server CPU capacity exceeded: " + used.add(vcpu) + " / " + server.getCpuCores() + " cores");
        }
        if (server.getRamGb() != null) {
            BigDecimal used = vmRepo.sumRamByServer(server.getId());
            if (used.add(ram).compareTo(BigDecimal.valueOf(server.getRamGb())) > 0)
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Server RAM capacity exceeded: " + used.add(ram) + " / " + server.getRamGb() + " GB");
        }
        if (server.getTotalDiskGb() != null) {
            BigDecimal used = vmRepo.sumDiskByServer(server.getId());
            if (used.add(disk).compareTo(BigDecimal.valueOf(server.getTotalDiskGb())) > 0)
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Server disk capacity exceeded: " + used.add(disk) + " / " + server.getTotalDiskGb() + " GB");
        }
    }

    private ResponseStatusException quotaExceeded(String resource, BigDecimal requested, BigDecimal max) {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
            "Quota exceeded for " + resource + ": requested " + requested + ", limit " + max);
    }

    private VmAccessGrant grantAccess(VirtualMachine vm, User user, String role, User grantedBy) {
        return grantRepo.save(VmAccessGrant.builder()
            .vm(vm)
            .user(user)
            .accessRole(role)
            .grantedBy(grantedBy)
            .build());
    }

    private void validateAccessRole(String role) {
        if (!role.equals("OWNER") && !role.equals("OPERATOR") && !role.equals("VIEWER")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid access role. Must be OWNER, OPERATOR, or VIEWER");
        }
    }

    private void requirePermission(User actor, String permission) {
        if (!actor.getAllPermissions().contains(permission)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Missing permission: " + permission);
        }
    }

    private VirtualMachine findVmOrThrow(UUID id) {
        return vmRepo.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "VM not found: " + id));
    }

    // -------------------------------------------------------
    // Mappers
    // -------------------------------------------------------

    private VmDto toDto(VirtualMachine v) {
        return new VmDto(
            v.getId(),
            v.getPhysicalServer().getId(),
            v.getPhysicalServer().getHostname(),
            v.getName(),
            v.getType(),
            v.getStatus(),
            v.getVcpuCount(),
            v.getRamGb(),
            v.getDiskGb(),
            v.getVgpuCount(),
            v.getAssignedUser() != null ? v.getAssignedUser().getUsername() : null,
            v.getAssignedProject(),
            v.getPeriodStart(),
            v.getPeriodEnd(),
            v.getOsImage(),
            v.getResourceRequestId(),
            v.getNotes(),
            v.getCreatedAt(),
            v.getUpdatedAt()
        );
    }

    private VmAccessGrantDto toGrantDto(VmAccessGrant g) {
        return new VmAccessGrantDto(
            g.getId(),
            g.getVm().getId(),
            g.getUser().getId(),
            g.getUser().getUsername(),
            g.getAccessRole(),
            g.getGrantedBy() != null ? g.getGrantedBy().getUsername() : null,
            g.getGrantedAt()
        );
    }

    private QuotaDto toQuotaDto(ResourceQuota q) {
        boolean isUser = q.getUser() != null;
        String targetName = isUser ? q.getUser().getUsername() : q.getProjectName();
        BigDecimal usedVcpu  = isUser ? quotaRepo.sumVcpuByUser(q.getUser().getId())
                                       : quotaRepo.sumVcpuByProject(q.getProjectName());
        BigDecimal usedRam   = isUser ? quotaRepo.sumRamByUser(q.getUser().getId())
                                       : quotaRepo.sumRamByProject(q.getProjectName());
        BigDecimal usedDisk  = isUser ? quotaRepo.sumDiskByUser(q.getUser().getId())
                                       : quotaRepo.sumDiskByProject(q.getProjectName());
        return new QuotaDto(
            q.getId(),
            isUser ? "USER" : "PROJECT",
            targetName,
            q.getMaxVcpu(), q.getMaxRamGb(), q.getMaxDiskGb(), q.getMaxVgpu(),
            usedVcpu, usedRam, usedDisk,
            q.getNotes()
        );
    }

    public bg.assetmanager.web.dto.server.BulkImportResult bulkImportVms(org.springframework.web.multipart.MultipartFile file, User actor) {
        String name = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";
        boolean isCsv = name.endsWith(".csv") || (file.getContentType() != null && file.getContentType().contains("csv"));
        try {
            java.util.List<CreateVmRequest> rows = isCsv ? parseCsvVms(file) : parseJsonVms(file);
            int created = 0, skipped = 0;
            java.util.List<bg.assetmanager.web.dto.server.BulkImportResult.RowError> errors = new java.util.ArrayList<>();
            for (int i = 0; i < rows.size(); i++) {
                try {
                    createVm(rows.get(i), actor);
                    created++;
                } catch (Exception e) {
                    errors.add(new bg.assetmanager.web.dto.server.BulkImportResult.RowError(i + 1, e.getMessage()));
                }
            }
            return new bg.assetmanager.web.dto.server.BulkImportResult(created, skipped, errors);
        } catch (Exception e) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST, "Failed to parse import file: " + e.getMessage());
        }
    }

    private UUID resolveServerId(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            // treat as hostname
            return serverRepo.findByHostname(value.trim())
                .map(bg.assetmanager.domain.server.PhysicalServer::getId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "No server found with hostname: " + value.trim()));
        }
    }

    private java.util.List<CreateVmRequest> parseJsonVms(org.springframework.web.multipart.MultipartFile file) throws Exception {
        java.util.List<java.util.Map<String, Object>> raw = objectMapper.readValue(file.getInputStream(),
            objectMapper.getTypeFactory().constructCollectionType(java.util.List.class, java.util.Map.class));
        java.util.List<CreateVmRequest> result = new java.util.ArrayList<>();
        for (java.util.Map<String, Object> m : raw) {
            String serverRef = m.containsKey("physicalServerId")
                ? String.valueOf(m.get("physicalServerId"))
                : m.containsKey("physicalServerHostname")
                    ? String.valueOf(m.get("physicalServerHostname"))
                    : null;
            result.add(new CreateVmRequest(
                resolveServerId(serverRef),
                (String) m.get("name"),
                parseVmType(m.containsKey("type") ? String.valueOf(m.get("type")) : null),
                parseBigDecimal(m.containsKey("vcpuCount") ? String.valueOf(m.get("vcpuCount")) : null),
                parseBigDecimal(m.containsKey("ramGb") ? String.valueOf(m.get("ramGb")) : null),
                parseBigDecimal(m.containsKey("diskGb") ? String.valueOf(m.get("diskGb")) : null),
                parseBigDecimal(m.containsKey("vgpuCount") ? String.valueOf(m.get("vgpuCount")) : null),
                parseUuid(m.containsKey("assignedUserId") ? String.valueOf(m.get("assignedUserId")) : null),
                (String) m.getOrDefault("assignedProject", null),
                parseDate(m.containsKey("periodStart") ? String.valueOf(m.get("periodStart")) : null),
                parseDate(m.containsKey("periodEnd") ? String.valueOf(m.get("periodEnd")) : null),
                (String) m.getOrDefault("osImage", null),
                parseUuid(m.containsKey("resourceRequestId") ? String.valueOf(m.get("resourceRequestId")) : null),
                (String) m.getOrDefault("notes", null)
            ));
        }
        return result;
    }

    private java.util.List<CreateVmRequest> parseCsvVms(org.springframework.web.multipart.MultipartFile file) throws Exception {
        java.util.List<CreateVmRequest> result = new java.util.ArrayList<>();
        try (java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(file.getInputStream()))) {
            String header = reader.readLine();
            if (header == null) return result;
            String[] cols = header.split(",");
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                String[] vals = parseCsvLine(line);
                java.util.Map<String, String> m = new java.util.LinkedHashMap<>();
                for (int i = 0; i < cols.length && i < vals.length; i++) m.put(cols[i].trim(), vals[i].trim());
                String serverRef = m.containsKey("physicalServerId") && !m.get("physicalServerId").isBlank()
                    ? m.get("physicalServerId")
                    : m.getOrDefault("physicalServerHostname", null);
                result.add(new CreateVmRequest(
                    resolveServerId(serverRef),
                    m.get("name"),
                    parseVmType(m.get("type")),
                    parseBigDecimal(m.get("vcpuCount")),
                    parseBigDecimal(m.get("ramGb")),
                    parseBigDecimal(m.get("diskGb")),
                    parseBigDecimal(m.get("vgpuCount")),
                    parseUuid(m.get("assignedUserId")),
                    m.get("assignedProject"),
                    parseDate(m.get("periodStart")),
                    parseDate(m.get("periodEnd")),
                    m.get("osImage"),
                    parseUuid(m.get("resourceRequestId")),
                    m.get("notes")
                ));
            }
        }
        return result;
    }

    private static String[] parseCsvLine(String line) {
        java.util.List<String> tokens = new java.util.ArrayList<>();
        boolean inQuote = false;
        StringBuilder sb = new StringBuilder();
        for (char c : line.toCharArray()) {
            if (c == '"') { inQuote = !inQuote; }
            else if (c == ',' && !inQuote) { tokens.add(sb.toString()); sb.setLength(0); }
            else { sb.append(c); }
        }
        tokens.add(sb.toString());
        return tokens.toArray(new String[0]);
    }

    private static java.math.BigDecimal parseBigDecimal(String s) {
        if (s == null || s.isBlank()) return null;
        try { return new java.math.BigDecimal(s.trim()); } catch (NumberFormatException e) { return null; }
    }

    private static java.time.LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try { return java.time.LocalDate.parse(s.trim()); } catch (Exception e) { return null; }
    }

    private static java.util.UUID parseUuid(String s) {
        if (s == null || s.isBlank()) return null;
        try { return java.util.UUID.fromString(s.trim()); } catch (Exception e) { return null; }
    }

    private static bg.assetmanager.domain.server.VmType parseVmType(String s) {
        if (s == null || s.isBlank()) return bg.assetmanager.domain.server.VmType.VM;
        try { return bg.assetmanager.domain.server.VmType.valueOf(s.trim().toUpperCase()); }
        catch (Exception e) { return bg.assetmanager.domain.server.VmType.VM; }
    }
}
