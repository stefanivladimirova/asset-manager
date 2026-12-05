package bg.assetmanager.service.monitoring;

import bg.assetmanager.domain.server.*;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.repository.server.VirtualMachineRepository;
import bg.assetmanager.repository.server.VmMetricsSnapshotRepository;
import bg.assetmanager.web.dto.monitoring.FleetMonitorDto;
import bg.assetmanager.web.dto.monitoring.ServerMonitorDto;
import bg.assetmanager.web.dto.monitoring.VmMonitorDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * М6 — Monitoring Dashboard.
 *
 * Метриките са симулирани (МП изискване: "симулирани данни за целите на демото").
 * Генерирането на snapshot-и се извършва от VmLifecycleService.generateAndRecordMetrics().
 * Този сервис агрегира последните налични snapshot-и за dashboard изглед.
 *
 * Endpoints:
 *  GET  /monitoring/fleet               — флотов dashboard
 *  GET  /monitoring/servers/{id}        — dashboard за един сървър
 *  POST /monitoring/fleet/refresh       — генерира нови snapshots за всички ACTIVE VM
 */
@Service
@RequiredArgsConstructor
public class MonitoringService {

    private final PhysicalServerRepository serverRepo;
    private final VirtualMachineRepository vmRepo;
    private final VmMetricsSnapshotRepository metricsRepo;

    // -------------------------------------------------------
    // Fleet dashboard
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public FleetMonitorDto getFleetDashboard() {
        List<PhysicalServer> servers = serverRepo.findAll().stream()
            .filter(s -> s.getStatus() != ServerStatus.DECOMMISSIONED)
            .toList();

        List<ServerMonitorDto> serverDtos = servers.stream()
            .map(this::buildServerMonitor)
            .toList();

        int activeServers     = (int) servers.stream().filter(s -> s.getStatus() == ServerStatus.ACTIVE).count();
        int maintenanceServer = (int) servers.stream().filter(s -> s.getStatus() == ServerStatus.MAINTENANCE).count();
        int suspendedServers  = (int) servers.stream().filter(s -> s.getStatus() == ServerStatus.SUSPENDED).count();

        int totalVms     = serverDtos.stream().mapToInt(ServerMonitorDto::totalVms).sum();
        int activeVms    = serverDtos.stream().mapToInt(ServerMonitorDto::activeVms).sum();
        int suspendedVms = serverDtos.stream().mapToInt(ServerMonitorDto::suspendedVms).sum();

        // Fleet averages — only VMs that have a snapshot
        List<VmMonitorDto> activeWithMetrics = serverDtos.stream()
            .flatMap(s -> s.vms().stream())
            .filter(v -> v.status() == VmStatus.ACTIVE && v.cpuUsagePct() != null)
            .toList();

        int noMetrics = (int) serverDtos.stream()
            .flatMap(s -> s.vms().stream())
            .filter(v -> v.status() == VmStatus.ACTIVE && v.cpuUsagePct() == null)
            .count();

        BigDecimal fleetCpu  = average(activeWithMetrics.stream().map(VmMonitorDto::cpuUsagePct).toList());
        BigDecimal fleetRam  = average(activeWithMetrics.stream().map(VmMonitorDto::ramUsagePct).toList());
        BigDecimal fleetDisk = average(activeWithMetrics.stream().map(VmMonitorDto::diskUsagePct).toList());

        return new FleetMonitorDto(
            servers.size(), activeServers, maintenanceServer, suspendedServers,
            totalVms, activeVms, suspendedVms,
            fleetCpu, fleetRam, fleetDisk,
            noMetrics, Instant.now(),
            serverDtos
        );
    }

    // -------------------------------------------------------
    // Single-server dashboard
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public ServerMonitorDto getServerDashboard(UUID serverId) {
        PhysicalServer server = serverRepo.findById(serverId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Server not found: " + serverId));
        return buildServerMonitor(server);
    }

    // -------------------------------------------------------
    // Batch metrics refresh — generates new snapshots for all ACTIVE VMs
    // -------------------------------------------------------

    @Transactional
    public int refreshAllMetrics() {
        List<VirtualMachine> activeVms = vmRepo.findByStatus(VmStatus.ACTIVE);
        Random rnd = new Random();

        // Time-aware load: weekday 08-18 EET = high, nights/weekends = low
        ZonedDateTime now     = ZonedDateTime.now(ZoneId.of("Europe/Sofia"));
        int           hour    = now.getHour();
        DayOfWeek     dow     = now.getDayOfWeek();
        boolean isBusinessHour = (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY)
            && hour >= 8 && hour < 18;
        double loadFactor = isBusinessHour ? 1.0
            : (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) ? 0.25
            : 0.35;

        double cpuMin  = isBusinessHour ? 35 : 5;
        double cpuMax  = isBusinessHour ? 90 : 25;
        double ramMin  = isBusinessHour ? 45 : 20;
        double ramMax  = isBusinessHour ? 85 : 45;
        double netMult = loadFactor;

        for (VirtualMachine vm : activeVms) {
            VmMetricsSnapshot snapshot = VmMetricsSnapshot.builder()
                .vm(vm)
                .cpuUsagePct(randomPct(rnd, cpuMin, cpuMax))
                .ramUsagePct(randomPct(rnd, ramMin, ramMax))
                .diskUsagePct(randomPct(rnd, 20, 60))
                .networkRxMb(randomMb(rnd, 0.1 * netMult, 50 * netMult))
                .networkTxMb(randomMb(rnd, 0.1 * netMult, 20 * netMult))
                .build();
            metricsRepo.save(snapshot);
        }
        return activeVms.size();
    }

    // -------------------------------------------------------
    // Helpers
    // -------------------------------------------------------

    private ServerMonitorDto buildServerMonitor(PhysicalServer server) {
        List<VirtualMachine> vms = vmRepo.findByPhysicalServerId(server.getId()).stream()
            .filter(v -> v.getStatus() != VmStatus.DELETED)
            .toList();

        List<VmMonitorDto> vmDtos = vms.stream()
            .map(this::buildVmMonitor)
            .toList();

        int activeCount    = (int) vmDtos.stream().filter(v -> v.status() == VmStatus.ACTIVE).count();
        int suspendedCount = (int) vmDtos.stream().filter(v -> v.status() == VmStatus.SUSPENDED).count();

        List<VmMonitorDto> activeWithMetrics = vmDtos.stream()
            .filter(v -> v.status() == VmStatus.ACTIVE && v.cpuUsagePct() != null)
            .toList();

        BigDecimal avgCpu  = average(activeWithMetrics.stream().map(VmMonitorDto::cpuUsagePct).toList());
        BigDecimal avgRam  = average(activeWithMetrics.stream().map(VmMonitorDto::ramUsagePct).toList());
        BigDecimal avgDisk = average(activeWithMetrics.stream().map(VmMonitorDto::diskUsagePct).toList());

        return new ServerMonitorDto(
            server.getId(), server.getHostname(), server.getInventoryNumber(), server.getStatus(),
            server.getLocationBuilding(), server.getLocationRoom(),
            vmDtos.size(), activeCount, suspendedCount,
            avgCpu, avgRam, avgDisk,
            vmDtos
        );
    }

    private VmMonitorDto buildVmMonitor(VirtualMachine vm) {
        Optional<VmMetricsSnapshot> latest = metricsRepo.findLatestByVmId(vm.getId());

        return new VmMonitorDto(
            vm.getId(), vm.getName(), vm.getStatus(),
            vm.getAssignedUser() != null ? vm.getAssignedUser().getUsername() : null,
            vm.getAssignedProject(),
            latest.map(VmMetricsSnapshot::getCpuUsagePct).orElse(null),
            latest.map(VmMetricsSnapshot::getRamUsagePct).orElse(null),
            latest.map(VmMetricsSnapshot::getDiskUsagePct).orElse(null),
            latest.map(VmMetricsSnapshot::getNetworkRxMb).orElse(null),
            latest.map(VmMetricsSnapshot::getNetworkTxMb).orElse(null),
            latest.map(VmMetricsSnapshot::getRecordedAt).orElse(null)
        );
    }

    private BigDecimal average(List<BigDecimal> values) {
        List<BigDecimal> nonNull = values.stream().filter(Objects::nonNull).toList();
        if (nonNull.isEmpty()) return null;
        BigDecimal sum = nonNull.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(nonNull.size()), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal randomPct(Random rnd, double min, double max) {
        double value = min + (max - min) * rnd.nextDouble();
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal randomMb(Random rnd, double min, double max) {
        double value = min + (max - min) * rnd.nextDouble();
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }
}
