package bg.assetmanager.service.monitoring;

import bg.assetmanager.domain.server.*;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.repository.server.VirtualMachineRepository;
import bg.assetmanager.repository.server.VmMetricsSnapshotRepository;
import bg.assetmanager.web.dto.monitoring.FleetMonitorDto;
import bg.assetmanager.web.dto.monitoring.ServerMonitorDto;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MonitoringServiceTest {

    @Mock PhysicalServerRepository serverRepo;
    @Mock VirtualMachineRepository vmRepo;
    @Mock VmMetricsSnapshotRepository metricsRepo;

    @InjectMocks MonitoringService service;

    // -------------------------------------------------------
    // getServerDashboard
    // -------------------------------------------------------

    @Test
    void getServerDashboard_serverNotFound_throwsNotFound() {
        UUID id = UUID.randomUUID();
        when(serverRepo.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getServerDashboard(id))
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("not found");
    }

    @Test
    void getServerDashboard_noVms_returnsEmptyVmList() throws Exception {
        PhysicalServer s = server("srv-empty", ServerStatus.ACTIVE);
        when(serverRepo.findById(s.getId())).thenReturn(Optional.of(s));
        when(vmRepo.findByPhysicalServerId(s.getId())).thenReturn(List.of());

        ServerMonitorDto result = service.getServerDashboard(s.getId());

        assertThat(result.totalVms()).isZero();
        assertThat(result.activeVms()).isZero();
        assertThat(result.vms()).isEmpty();
        assertThat(result.avgCpuPct()).isNull();
    }

    @Test
    void getServerDashboard_withActiveVmAndSnapshot_returnsMetrics() throws Exception {
        PhysicalServer s = server("srv-1", ServerStatus.ACTIVE);
        VirtualMachine vm = vm(s, VmStatus.ACTIVE, "vm-1");
        VmMetricsSnapshot snap = snapshot(vm, new BigDecimal("55.00"),
            new BigDecimal("60.00"), new BigDecimal("40.00"));

        when(serverRepo.findById(s.getId())).thenReturn(Optional.of(s));
        when(vmRepo.findByPhysicalServerId(s.getId())).thenReturn(List.of(vm));
        when(metricsRepo.findLatestByVmId(vm.getId())).thenReturn(Optional.of(snap));

        ServerMonitorDto result = service.getServerDashboard(s.getId());

        assertThat(result.totalVms()).isEqualTo(1);
        assertThat(result.activeVms()).isEqualTo(1);
        assertThat(result.avgCpuPct()).isEqualByComparingTo(new BigDecimal("55.00"));
        assertThat(result.avgRamPct()).isEqualByComparingTo(new BigDecimal("60.00"));
        assertThat(result.vms()).hasSize(1);
        assertThat(result.vms().get(0).cpuUsagePct()).isEqualByComparingTo(new BigDecimal("55.00"));
    }

    @Test
    void getServerDashboard_deletedVmsExcluded() throws Exception {
        PhysicalServer s = server("srv-2", ServerStatus.ACTIVE);
        VirtualMachine active  = vm(s, VmStatus.ACTIVE,  "vm-active");
        VirtualMachine deleted = vm(s, VmStatus.DELETED, "vm-deleted");

        when(serverRepo.findById(s.getId())).thenReturn(Optional.of(s));
        when(vmRepo.findByPhysicalServerId(s.getId())).thenReturn(List.of(active, deleted));
        when(metricsRepo.findLatestByVmId(active.getId())).thenReturn(Optional.empty());

        ServerMonitorDto result = service.getServerDashboard(s.getId());

        assertThat(result.totalVms()).isEqualTo(1);
        assertThat(result.vms().stream().map(v -> v.status())).doesNotContain(VmStatus.DELETED);
    }

    @Test
    void getServerDashboard_activeVmNoSnapshot_avgIsNull() throws Exception {
        PhysicalServer s = server("srv-3", ServerStatus.ACTIVE);
        VirtualMachine vm = vm(s, VmStatus.ACTIVE, "vm-no-snap");

        when(serverRepo.findById(s.getId())).thenReturn(Optional.of(s));
        when(vmRepo.findByPhysicalServerId(s.getId())).thenReturn(List.of(vm));
        when(metricsRepo.findLatestByVmId(vm.getId())).thenReturn(Optional.empty());

        ServerMonitorDto result = service.getServerDashboard(s.getId());

        assertThat(result.avgCpuPct()).isNull();
        assertThat(result.vms().get(0).cpuUsagePct()).isNull();
    }

    // -------------------------------------------------------
    // getFleetDashboard
    // -------------------------------------------------------

    @Test
    void getFleetDashboard_excludesDecommissionedServers() throws Exception {
        PhysicalServer active = server("srv-active", ServerStatus.ACTIVE);
        PhysicalServer decom  = server("srv-decom",  ServerStatus.DECOMMISSIONED);

        when(serverRepo.findAll()).thenReturn(List.of(active, decom));
        when(vmRepo.findByPhysicalServerId(active.getId())).thenReturn(List.of());

        FleetMonitorDto result = service.getFleetDashboard();

        assertThat(result.totalServers()).isEqualTo(1);
        assertThat(result.servers()).hasSize(1);
        assertThat(result.servers().get(0).hostname()).isEqualTo("srv-active");
    }

    @Test
    void getFleetDashboard_countsServerStatuses() throws Exception {
        PhysicalServer s1 = server("srv-active",      ServerStatus.ACTIVE);
        PhysicalServer s2 = server("srv-maintenance", ServerStatus.MAINTENANCE);
        PhysicalServer s3 = server("srv-suspended",   ServerStatus.SUSPENDED);

        when(serverRepo.findAll()).thenReturn(List.of(s1, s2, s3));
        for (var s : List.of(s1, s2, s3)) {
            when(vmRepo.findByPhysicalServerId(s.getId())).thenReturn(List.of());
        }

        FleetMonitorDto result = service.getFleetDashboard();

        assertThat(result.totalServers()).isEqualTo(3);
        assertThat(result.activeServers()).isEqualTo(1);
        assertThat(result.serversInMaintenance()).isEqualTo(1);
        assertThat(result.suspendedServers()).isEqualTo(1);
    }

    @Test
    void getFleetDashboard_aggregatesVmMetrics() throws Exception {
        PhysicalServer s = server("srv-1", ServerStatus.ACTIVE);
        VirtualMachine vm1 = vm(s, VmStatus.ACTIVE, "vm-1");
        VirtualMachine vm2 = vm(s, VmStatus.ACTIVE, "vm-2");

        when(serverRepo.findAll()).thenReturn(List.of(s));
        when(vmRepo.findByPhysicalServerId(s.getId())).thenReturn(List.of(vm1, vm2));
        when(metricsRepo.findLatestByVmId(vm1.getId())).thenReturn(
            Optional.of(snapshot(vm1, new BigDecimal("40.00"), new BigDecimal("50.00"), new BigDecimal("30.00"))));
        when(metricsRepo.findLatestByVmId(vm2.getId())).thenReturn(
            Optional.of(snapshot(vm2, new BigDecimal("60.00"), new BigDecimal("70.00"), new BigDecimal("50.00"))));

        FleetMonitorDto result = service.getFleetDashboard();

        assertThat(result.activeVms()).isEqualTo(2);
        assertThat(result.fleetAvgCpuPct()).isEqualByComparingTo(new BigDecimal("50.00"));
        assertThat(result.fleetAvgRamPct()).isEqualByComparingTo(new BigDecimal("60.00"));
        assertThat(result.vmsWithNoMetrics()).isZero();
    }

    @Test
    void getFleetDashboard_tracksVmsWithNoMetrics() throws Exception {
        PhysicalServer s = server("srv-1", ServerStatus.ACTIVE);
        VirtualMachine vm = vm(s, VmStatus.ACTIVE, "vm-no-snap");

        when(serverRepo.findAll()).thenReturn(List.of(s));
        when(vmRepo.findByPhysicalServerId(s.getId())).thenReturn(List.of(vm));
        when(metricsRepo.findLatestByVmId(vm.getId())).thenReturn(Optional.empty());

        FleetMonitorDto result = service.getFleetDashboard();

        assertThat(result.vmsWithNoMetrics()).isEqualTo(1);
        assertThat(result.fleetAvgCpuPct()).isNull();
    }

    // -------------------------------------------------------
    // refreshAllMetrics
    // -------------------------------------------------------

    @Test
    void refreshAllMetrics_generatesSnapshotForEachActiveVm() throws Exception {
        PhysicalServer s = server("srv-1", ServerStatus.ACTIVE);
        VirtualMachine vm1 = vm(s, VmStatus.ACTIVE, "vm-1");
        VirtualMachine vm2 = vm(s, VmStatus.ACTIVE, "vm-2");

        when(vmRepo.findByStatus(VmStatus.ACTIVE)).thenReturn(List.of(vm1, vm2));
        when(metricsRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        int count = service.refreshAllMetrics();

        assertThat(count).isEqualTo(2);
        verify(metricsRepo, times(2)).save(any(VmMetricsSnapshot.class));
    }

    @Test
    void refreshAllMetrics_noActiveVms_returnsZero() {
        when(vmRepo.findByStatus(VmStatus.ACTIVE)).thenReturn(List.of());

        int count = service.refreshAllMetrics();

        assertThat(count).isZero();
        verifyNoInteractions(metricsRepo);
    }

    // -------------------------------------------------------
    // Helpers
    // -------------------------------------------------------

    private PhysicalServer server(String hostname, ServerStatus status) throws Exception {
        PhysicalServer s = PhysicalServer.builder().hostname(hostname).status(status).build();
        setField(s, "id", UUID.randomUUID());
        return s;
    }

    private VirtualMachine vm(PhysicalServer server, VmStatus status, String name) throws Exception {
        VirtualMachine vm = VirtualMachine.builder()
            .physicalServer(server)
            .name(name)
            .type(VmType.VM)
            .status(status)
            .build();
        setField(vm, "id", UUID.randomUUID());
        return vm;
    }

    private VmMetricsSnapshot snapshot(VirtualMachine vm,
                                        BigDecimal cpu, BigDecimal ram, BigDecimal disk) {
        return VmMetricsSnapshot.builder()
            .vm(vm)
            .cpuUsagePct(cpu)
            .ramUsagePct(ram)
            .diskUsagePct(disk)
            .networkRxMb(new BigDecimal("5.00"))
            .networkTxMb(new BigDecimal("2.00"))
            .build();
    }

    private void setField(Object obj, String fieldName, Object value) throws Exception {
        Field f = obj.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(obj, value);
    }
}
