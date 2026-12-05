package bg.assetmanager.service.vm;

import bg.assetmanager.domain.server.*;
import bg.assetmanager.domain.user.*;
import bg.assetmanager.repository.server.*;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.web.dto.allocation.VmDto;
import bg.assetmanager.web.dto.vm.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("VmLifecycleService")
class VmLifecycleServiceTest {

    @Mock VirtualMachineRepository vmRepo;
    @Mock VmStatusTransitionRepository transitionRepo;
    @Mock ContainerConfigRepository containerConfigRepo;
    @Mock VmMetricsSnapshotRepository metricsRepo;
    @Mock AuditService auditService;

    @InjectMocks VmLifecycleService service;

    private User admin;
    private PhysicalServer activeServer;

    @BeforeEach
    void setUp() throws Exception {
        admin = userWithPermissions("admin", "VM_LIFECYCLE", "VM_EDIT", "VM_METRICS_VIEW");
        activeServer = serverWithStatus(ServerStatus.ACTIVE, "srv-active");
    }

    // -------------------------------------------------------
    // applyLifecycleAction
    // -------------------------------------------------------

    @Nested
    @DisplayName("applyLifecycleAction")
    class LifecycleTransitionTests {

        @Test
        @DisplayName("START: CREATING → ACTIVE")
        void start_creatingToActive() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.CREATING, "vm-start");
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));
            when(vmRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(transitionRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            VmDto result = service.applyLifecycleAction(vm.getId(),
                new VmLifecycleRequest("START", null), admin);

            assertThat(result.status()).isEqualTo(VmStatus.ACTIVE);
            verify(transitionRepo).save(argThat(t ->
                t.getFromStatus() == VmStatus.CREATING
                && t.getToStatus() == VmStatus.ACTIVE
                && t.getTriggerReason().equals("START")));
        }

        @Test
        @DisplayName("SUSPEND: ACTIVE → SUSPENDED")
        void suspend_activeToSuspended() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.ACTIVE, "vm-suspend");
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));
            when(vmRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(transitionRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            VmDto result = service.applyLifecycleAction(vm.getId(),
                new VmLifecycleRequest("SUSPEND", "Scheduled maintenance"), admin);

            assertThat(result.status()).isEqualTo(VmStatus.SUSPENDED);
        }

        @Test
        @DisplayName("RESUME: SUSPENDED → ACTIVE")
        void resume_suspendedToActive() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.SUSPENDED, "vm-resume");
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));
            when(vmRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(transitionRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            VmDto result = service.applyLifecycleAction(vm.getId(),
                new VmLifecycleRequest("RESUME", null), admin);

            assertThat(result.status()).isEqualTo(VmStatus.ACTIVE);
        }

        @Test
        @DisplayName("DELETE: ACTIVE → DELETED")
        void delete_anyToDeleted() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.ACTIVE, "vm-delete");
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));
            when(vmRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(transitionRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            VmDto result = service.applyLifecycleAction(vm.getId(),
                new VmLifecycleRequest("DELETE", null), admin);

            assertThat(result.status()).isEqualTo(VmStatus.DELETED);
        }

        @Test
        @DisplayName("невалиден преход — SUSPEND на CREATING → CONFLICT")
        void invalidTransition_throwsConflict() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.CREATING, "vm-invalid");
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));

            assertThatThrownBy(() ->
                service.applyLifecycleAction(vm.getId(),
                    new VmLifecycleRequest("SUSPEND", null), admin))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("SUSPEND requires ACTIVE");
        }

        @Test
        @DisplayName("непознато действие → BAD_REQUEST")
        void unknownAction_throwsBadRequest() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.ACTIVE, "vm-unknown");
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));

            assertThatThrownBy(() ->
                service.applyLifecycleAction(vm.getId(),
                    new VmLifecycleRequest("REBOOT", null), admin))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Unknown lifecycle action");
        }
    }

    // -------------------------------------------------------
    // bulkSuspendForMaintenance
    // -------------------------------------------------------

    @Nested
    @DisplayName("bulkSuspendForMaintenance")
    class BulkSuspendTests {

        @Test
        @DisplayName("спира всички ACTIVE VM на сървъра и записва transitions")
        void bulkSuspend_suspendsAllActiveVms() throws Exception {
            VirtualMachine vm1 = vmWithStatus(VmStatus.ACTIVE, "vm-1");
            VirtualMachine vm2 = vmWithStatus(VmStatus.ACTIVE, "vm-2");
            when(vmRepo.findByPhysicalServerIdAndStatus(activeServer.getId(), VmStatus.ACTIVE))
                .thenReturn(List.of(vm1, vm2));
            when(vmRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(transitionRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            int count = service.bulkSuspendForMaintenance(activeServer.getId(), admin);

            assertThat(count).isEqualTo(2);
            assertThat(vm1.getStatus()).isEqualTo(VmStatus.SUSPENDED);
            assertThat(vm2.getStatus()).isEqualTo(VmStatus.SUSPENDED);
            verify(transitionRepo, times(2)).save(argThat(t ->
                t.getTriggerReason().equals("MAINTENANCE_SUSPEND")));
        }

        @Test
        @DisplayName("без активни VM — не прави нищо, връща 0")
        void bulkSuspend_noActiveVms_returnsZero() {
            when(vmRepo.findByPhysicalServerIdAndStatus(activeServer.getId(), VmStatus.ACTIVE))
                .thenReturn(List.of());

            int count = service.bulkSuspendForMaintenance(activeServer.getId(), admin);

            assertThat(count).isZero();
            verify(transitionRepo, never()).save(any());
        }
    }

    // -------------------------------------------------------
    // Container config
    // -------------------------------------------------------

    @Nested
    @DisplayName("Container configuration")
    class ContainerConfigTests {

        @Test
        @DisplayName("setContainerConfig за DOCKER_CONTAINER — записва config")
        void setContainerConfig_success() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.CREATING, "container-01");
            vm.setType(VmType.DOCKER_CONTAINER);
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));
            when(containerConfigRepo.findByVmId(vm.getId())).thenReturn(Optional.empty());
            when(containerConfigRepo.save(any())).thenAnswer(inv -> {
                ContainerConfig c = inv.getArgument(0);
                setId(c, 1L);
                return c;
            });

            SetContainerConfigRequest req = new SetContainerConfigRequest(
                "nginx", "1.25-alpine",
                "[{\"hostPort\":8080,\"containerPort\":80}]",
                "{\"ENV\":\"prod\"}", null, "always", "bridge", null
            );

            ContainerConfigDto result = service.setContainerConfig(vm.getId(), req, admin);

            assertThat(result.imageName()).isEqualTo("nginx");
            assertThat(result.imageTag()).isEqualTo("1.25-alpine");
            verify(containerConfigRepo).save(any(ContainerConfig.class));
        }

        @Test
        @DisplayName("setContainerConfig за VM type → CONFLICT")
        void setContainerConfig_wrongType_throwsConflict() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.CREATING, "plain-vm");
            // type defaults to VM
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));

            assertThatThrownBy(() ->
                service.setContainerConfig(vm.getId(),
                    new SetContainerConfigRequest("nginx", null, null, null, null, null, null, null),
                    admin))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("DOCKER_CONTAINER");
        }
    }

    // -------------------------------------------------------
    // Metrics
    // -------------------------------------------------------

    @Nested
    @DisplayName("Metrics")
    class MetricsTests {

        @Test
        @DisplayName("generateAndRecordMetrics за ACTIVE VM — персистира snapshot")
        void generateMetrics_activeVm_success() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.ACTIVE, "vm-metrics");
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));
            when(metricsRepo.save(any())).thenAnswer(inv -> {
                VmMetricsSnapshot s = inv.getArgument(0);
                setId(s, 1L);
                return s;
            });

            VmMetricsDto result = service.generateAndRecordMetrics(vm.getId(), admin);

            assertThat(result.cpuUsagePct()).isBetween(
                BigDecimal.valueOf(0), BigDecimal.valueOf(100));
            verify(metricsRepo).save(any(VmMetricsSnapshot.class));
        }

        @Test
        @DisplayName("generateAndRecordMetrics за SUSPENDED VM → CONFLICT")
        void generateMetrics_suspendedVm_throwsConflict() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.SUSPENDED, "vm-off");
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));

            assertThatThrownBy(() ->
                service.generateAndRecordMetrics(vm.getId(), admin))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("ACTIVE");
        }
    }

    // -------------------------------------------------------
    // Helpers
    // -------------------------------------------------------

    private User userWithPermissions(String username, String... permissions) {
        User user = User.builder().id(UUID.randomUUID()).username(username).build();
        Role role = Role.builder().name("ROLE_TEST").permissions(new HashSet<>()).build();
        for (String p : permissions) {
            role.getPermissions().add(Permission.builder().name(p).build());
        }
        user.setRoles(Set.of(role));
        return user;
    }

    private PhysicalServer serverWithStatus(ServerStatus status, String hostname) throws Exception {
        PhysicalServer s = PhysicalServer.builder().hostname(hostname).status(status).build();
        setId(s, UUID.randomUUID());
        return s;
    }

    private VirtualMachine vmWithStatus(VmStatus status, String name) throws Exception {
        VirtualMachine vm = VirtualMachine.builder()
            .physicalServer(activeServer)
            .name(name)
            .type(VmType.VM)
            .status(status)
            .vcpuCount(new BigDecimal("2"))
            .ramGb(new BigDecimal("4"))
            .diskGb(new BigDecimal("20"))
            .build();
        setId(vm, UUID.randomUUID());
        return vm;
    }

    private <T> void setId(T obj, Object id) throws Exception {
        Field f = obj.getClass().getDeclaredField("id");
        f.setAccessible(true);
        f.set(obj, id);
    }
}
