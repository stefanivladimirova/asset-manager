package bg.assetmanager.service.allocation;

import bg.assetmanager.domain.allocation.ResourceQuota;
import bg.assetmanager.domain.allocation.VmAccessGrant;
import bg.assetmanager.domain.server.*;
import bg.assetmanager.domain.user.*;
import bg.assetmanager.repository.allocation.ResourceQuotaRepository;
import bg.assetmanager.repository.allocation.VmAccessGrantRepository;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.repository.server.VirtualMachineRepository;
import bg.assetmanager.repository.user.UserRepository;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.web.dto.allocation.*;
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
@DisplayName("AllocationService")
class AllocationServiceTest {

    @Mock VirtualMachineRepository vmRepo;
    @Mock PhysicalServerRepository serverRepo;
    @Mock UserRepository userRepo;
    @Mock ResourceQuotaRepository quotaRepo;
    @Mock VmAccessGrantRepository grantRepo;
    @Mock AuditService auditService;

    @InjectMocks AllocationService service;

    private User admin;
    private User student;
    private PhysicalServer activeServer;
    private PhysicalServer orderedServer;

    @BeforeEach
    void setUp() throws Exception {
        admin = userWithPermissions("admin",
            "VM_CREATE", "VM_EDIT", "VM_DELETE", "VM_ACCESS_MANAGE", "QUOTA_MANAGE", "QUOTA_VIEW");
        student = userWithPermissions("student");

        activeServer  = serverWithStatus(ServerStatus.ACTIVE,  "srv-active");
        orderedServer = serverWithStatus(ServerStatus.ORDERED, "srv-ordered");
    }

    // -------------------------------------------------------
    // createVm
    // -------------------------------------------------------

    @Nested
    @DisplayName("createVm")
    class CreateVmTests {

        @Test
        @DisplayName("успешно създаване на VM на ACTIVE сървър — без квоти")
        void createVm_success_noQuota() throws Exception {
            when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));
            when(quotaRepo.findByUserId(admin.getId())).thenReturn(Optional.empty());
            when(vmRepo.save(any())).thenAnswer(inv -> {
                VirtualMachine vm = inv.getArgument(0);
                setId(vm, UUID.randomUUID());
                return vm;
            });
            when(grantRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            CreateVmRequest req = new CreateVmRequest(
                activeServer.getId(), "research-vm-01", VmType.VM,
                new BigDecimal("4"), new BigDecimal("16"), new BigDecimal("100"),
                null, admin.getId(), null, null, null, "Ubuntu 24.04", null, null
            );

            when(userRepo.findById(admin.getId())).thenReturn(Optional.of(admin));

            VmDto result = service.createVm(req, admin);

            assertThat(result.name()).isEqualTo("research-vm-01");
            assertThat(result.status()).isEqualTo(VmStatus.CREATING);
            verify(vmRepo).save(any(VirtualMachine.class));
            verify(grantRepo).save(any(VmAccessGrant.class));  // OWNER grant
        }

        @Test
        @DisplayName("сървър не е ACTIVE → CONFLICT")
        void createVm_serverNotActive_throwsConflict() {
            when(serverRepo.findById(orderedServer.getId())).thenReturn(Optional.of(orderedServer));

            CreateVmRequest req = new CreateVmRequest(
                orderedServer.getId(), "vm-fail", VmType.VM,
                new BigDecimal("2"), new BigDecimal("8"), new BigDecimal("50"),
                null, null, null, null, null, null, null, null
            );

            assertThatThrownBy(() -> service.createVm(req, admin))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("ACTIVE");
        }

        @Test
        @DisplayName("квотата за vCPU е надхвърлена → UNPROCESSABLE_ENTITY")
        void createVm_quotaExceeded_throwsUnprocessable() {
            when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));
            when(userRepo.findById(student.getId())).thenReturn(Optional.of(student));

            ResourceQuota quota = ResourceQuota.builder()
                .user(student)
                .maxVcpu(new BigDecimal("8"))
                .build();
            when(quotaRepo.findByUserId(student.getId())).thenReturn(Optional.of(quota));
            when(quotaRepo.sumVcpuByUser(student.getId())).thenReturn(new BigDecimal("6"));
            // Requesting 4 vCPUs, used 6, limit 8 → 10 > 8 → exceeded

            CreateVmRequest req = new CreateVmRequest(
                activeServer.getId(), "vm-quota-fail", VmType.VM,
                new BigDecimal("4"), new BigDecimal("8"), new BigDecimal("50"),
                null, student.getId(), null, null, null, null, null, null
            );

            assertThatThrownBy(() -> service.createVm(req, admin))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Quota exceeded")
                .hasMessageContaining("vCPU");
        }

        @Test
        @DisplayName("VM без assigned user — не извиква quota check")
        void createVm_noAssignedUser_noQuotaCheck() throws Exception {
            when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));
            when(vmRepo.save(any())).thenAnswer(inv -> {
                VirtualMachine vm = inv.getArgument(0);
                setId(vm, UUID.randomUUID());
                return vm;
            });

            CreateVmRequest req = new CreateVmRequest(
                activeServer.getId(), "unassigned-vm", VmType.VM,
                new BigDecimal("2"), new BigDecimal("4"), new BigDecimal("20"),
                null, null, null, null, null, null, null, null
            );

            service.createVm(req, admin);

            verify(quotaRepo, never()).findByUserId(any());
            verify(grantRepo, never()).save(any());  // no user → no OWNER grant
        }
    }

    // -------------------------------------------------------
    // deleteVm
    // -------------------------------------------------------

    @Nested
    @DisplayName("deleteVm")
    class DeleteVmTests {

        @Test
        @DisplayName("soft-delete — поставя статус DELETED")
        void deleteVm_setsStatusDeleted() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.ACTIVE, "vm-to-delete");
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));
            when(vmRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            service.deleteVm(vm.getId(), admin);

            assertThat(vm.getStatus()).isEqualTo(VmStatus.DELETED);
            verify(auditService).logEvent(eq("VM"), any(), eq("DELETE"), eq(admin), isNull(), eq(false), any());
        }
    }

    // -------------------------------------------------------
    // Access grants
    // -------------------------------------------------------

    @Nested
    @DisplayName("VM access grants")
    class AccessGrantTests {

        @Test
        @DisplayName("grantVmAccess — нов grant се записва")
        void grantVmAccess_newGrant_saved() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.ACTIVE, "vm-access");
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));
            when(userRepo.findById(student.getId())).thenReturn(Optional.of(student));
            when(grantRepo.findByVmIdAndUserId(vm.getId(), student.getId())).thenReturn(Optional.empty());
            when(grantRepo.save(any())).thenAnswer(inv -> {
                VmAccessGrant g = inv.getArgument(0);
                setGrantId(g, 1L);
                return g;
            });

            GrantAccessRequest req = new GrantAccessRequest(student.getId(), "VIEWER");
            VmAccessGrantDto result = service.grantVmAccess(vm.getId(), req, admin);

            assertThat(result.accessRole()).isEqualTo("VIEWER");
            verify(grantRepo).save(any(VmAccessGrant.class));
        }

        @Test
        @DisplayName("невалидна роля → BAD_REQUEST")
        void grantVmAccess_invalidRole_throwsBadRequest() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.ACTIVE, "vm-access");
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));
            when(userRepo.findById(student.getId())).thenReturn(Optional.of(student));

            GrantAccessRequest req = new GrantAccessRequest(student.getId(), "SUPERUSER");

            assertThatThrownBy(() -> service.grantVmAccess(vm.getId(), req, admin))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Invalid access role");
        }

        @Test
        @DisplayName("revokeVmAccess — извиква deleteByVmIdAndUserId")
        void revokeVmAccess_callsDelete() throws Exception {
            VirtualMachine vm = vmWithStatus(VmStatus.ACTIVE, "vm-revoke");
            when(vmRepo.findById(vm.getId())).thenReturn(Optional.of(vm));

            service.revokeVmAccess(vm.getId(), student.getId(), admin);

            verify(grantRepo).deleteByVmIdAndUserId(vm.getId(), student.getId());
        }
    }

    // -------------------------------------------------------
    // Quotas
    // -------------------------------------------------------

    @Nested
    @DisplayName("Quotas")
    class QuotaTests {

        @Test
        @DisplayName("setQuota за потребител — създава нова квота")
        void setQuota_forUser_createsQuota() {
            when(userRepo.findById(student.getId())).thenReturn(Optional.of(student));
            when(quotaRepo.findByUserId(student.getId())).thenReturn(Optional.empty());
            when(quotaRepo.save(any())).thenAnswer(inv -> {
                ResourceQuota q = inv.getArgument(0);
                setQuotaId(q, 1L);
                return q;
            });
            when(quotaRepo.sumVcpuByUser(any())).thenReturn(BigDecimal.ZERO);
            when(quotaRepo.sumRamByUser(any())).thenReturn(BigDecimal.ZERO);
            when(quotaRepo.sumDiskByUser(any())).thenReturn(BigDecimal.ZERO);

            SetQuotaRequest req = new SetQuotaRequest(
                student.getId(), null,
                new BigDecimal("16"), new BigDecimal("32"), new BigDecimal("500"),
                null, "Студентска квота"
            );

            QuotaDto result = service.setQuota(req, admin);

            assertThat(result.targetType()).isEqualTo("USER");
            assertThat(result.maxVcpu()).isEqualByComparingTo("16");
        }

        @Test
        @DisplayName("setQuota без userId и projectName → BAD_REQUEST")
        void setQuota_noTarget_throwsBadRequest() {
            SetQuotaRequest req = new SetQuotaRequest(null, null, null, null, null, null, null);

            assertThatThrownBy(() -> service.setQuota(req, admin))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("userId or projectName");
        }

        @Test
        @DisplayName("setQuota с userId И projectName → BAD_REQUEST")
        void setQuota_bothTargets_throwsBadRequest() {
            SetQuotaRequest req = new SetQuotaRequest(
                UUID.randomUUID(), "project-x", null, null, null, null, null);

            assertThatThrownBy(() -> service.setQuota(req, admin))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Only one of");
        }
    }

    // -------------------------------------------------------
    // Permission check
    // -------------------------------------------------------

    @Test
    @DisplayName("потребител без VM_CREATE → FORBIDDEN")
    void createVm_missingPermission_throwsForbidden() {
        CreateVmRequest req = new CreateVmRequest(
            activeServer.getId(), "vm-forbidden", VmType.VM,
            new BigDecimal("2"), new BigDecimal("4"), new BigDecimal("20"),
            null, null, null, null, null, null, null, null
        );

        assertThatThrownBy(() -> service.createVm(req, student))
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("Missing permission");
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

    private void setId(Object obj, UUID id) throws Exception {
        Field f = obj.getClass().getDeclaredField("id");
        f.setAccessible(true);
        f.set(obj, id);
    }

    private void setGrantId(VmAccessGrant g, Long id) throws Exception {
        Field f = VmAccessGrant.class.getDeclaredField("id");
        f.setAccessible(true);
        f.set(g, id);
    }

    private void setQuotaId(ResourceQuota q, Long id) throws Exception {
        Field f = ResourceQuota.class.getDeclaredField("id");
        f.setAccessible(true);
        f.set(q, id);
    }
}
