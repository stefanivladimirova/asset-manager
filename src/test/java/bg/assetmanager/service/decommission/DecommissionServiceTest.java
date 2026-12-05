package bg.assetmanager.service.decommission;

import bg.assetmanager.domain.decommission.DecommissionRecord;
import bg.assetmanager.domain.server.*;
import bg.assetmanager.domain.user.*;
import bg.assetmanager.repository.decommission.DecommissionRecordRepository;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.repository.server.VirtualMachineRepository;
import bg.assetmanager.service.lifecycle.ServerStateService;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.service.security.MfaService;
import bg.assetmanager.web.dto.decommission.DecommissionRecordDto;
import bg.assetmanager.web.dto.decommission.DecommissionRequest;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Field;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DecommissionServiceTest {

    @Mock PhysicalServerRepository serverRepo;
    @Mock VirtualMachineRepository vmRepo;
    @Mock DecommissionRecordRepository recordRepo;
    @Mock ServerStateService stateService;
    @Mock MfaService mfaService;
    @Mock AuditService auditService;

    @InjectMocks DecommissionService service;

    private User admin;
    private PhysicalServer activeServer;

    @BeforeEach
    void setUp() throws Exception {
        admin = userWithPermissions("admin", "SERVER_DECOMMISSION");
        activeServer = serverWithStatus(ServerStatus.ACTIVE, "srv-to-decom");
    }

    // -------------------------------------------------------
    // Permission + TOTP guard
    // -------------------------------------------------------

    @Test
    void decommission_missingPermission_throwsForbidden() {
        User noPerms = userWithPermissions("other");
        DecommissionRequest req = new DecommissionRequest("EOL", "DELETED", null, null, "123456");

        assertThatThrownBy(() -> service.decommission(activeServer.getId(), req, noPerms))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN));

        verifyNoInteractions(mfaService, stateService, recordRepo);
    }

    @Test
    void decommission_missingTotpCode_throwsBadRequest() {
        DecommissionRequest req = new DecommissionRequest("EOL", "DELETED", null, null, "");

        assertThatThrownBy(() -> service.decommission(activeServer.getId(), req, admin))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST))
            .hasMessageContaining("TOTP");

        verifyNoInteractions(mfaService, stateService, recordRepo);
    }

    @Test
    void decommission_invalidTotpCode_throwsUnauthorized() {
        DecommissionRequest req = new DecommissionRequest("EOL", "DELETED", null, null, "000000");

        doThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid MFA code"))
            .when(mfaService).verifyTotpOrThrow(admin.getId(), "000000");

        assertThatThrownBy(() -> service.decommission(activeServer.getId(), req, admin))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED));

        verifyNoInteractions(stateService, recordRepo);
    }

    // -------------------------------------------------------
    // Disposition validation
    // -------------------------------------------------------

    @Test
    void decommission_invalidDisposition_throwsBadRequest() {
        doNothing().when(mfaService).verifyTotpOrThrow(any(), eq("123456"));
        when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));

        DecommissionRequest req = new DecommissionRequest("EOL", "UNKNOWN", null, null, "123456");

        assertThatThrownBy(() -> service.decommission(activeServer.getId(), req, admin))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void decommission_migratedWithoutTargetServer_throwsBadRequest() {
        doNothing().when(mfaService).verifyTotpOrThrow(any(), eq("123456"));
        when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));

        DecommissionRequest req = new DecommissionRequest("EOL", "MIGRATED", null, null, "123456");

        assertThatThrownBy(() -> service.decommission(activeServer.getId(), req, admin))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST))
            .hasMessageContaining("targetServerId");
    }

    // -------------------------------------------------------
    // DELETED disposition
    // -------------------------------------------------------

    @Test
    void decommission_deleted_allVmsMarkedDeleted() throws Exception {
        doNothing().when(mfaService).verifyTotpOrThrow(any(), eq("123456"));
        when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));

        VirtualMachine vm1 = vmWithStatus(VmStatus.ACTIVE, "vm-1");
        VirtualMachine vm2 = vmWithStatus(VmStatus.SUSPENDED, "vm-2");
        when(vmRepo.findByPhysicalServerId(activeServer.getId())).thenReturn(List.of(vm1, vm2));
        when(vmRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        DecommissionRecord saved = buildRecord(activeServer, "DELETED", null, 2);
        when(recordRepo.save(any())).thenReturn(saved);

        DecommissionRequest req = new DecommissionRequest("End of life", "DELETED", null, null, "123456");
        DecommissionRecordDto result = service.decommission(activeServer.getId(), req, admin);

        assertThat(vm1.getStatus()).isEqualTo(VmStatus.DELETED);
        assertThat(vm2.getStatus()).isEqualTo(VmStatus.DELETED);
        verify(stateService).applyEvent(eq(activeServer.getId()),
            eq(ServerEvent.DECOMMISSION), eq(admin), eq(true), anyString());
        assertThat(result.vmsAffected()).isEqualTo(2);
    }

    @Test
    void decommission_deleted_alreadyDeletedVmsSkipped() throws Exception {
        doNothing().when(mfaService).verifyTotpOrThrow(any(), eq("123456"));
        when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));

        VirtualMachine active = vmWithStatus(VmStatus.ACTIVE, "vm-active");
        VirtualMachine deleted = vmWithStatus(VmStatus.DELETED, "vm-already-deleted");
        when(vmRepo.findByPhysicalServerId(activeServer.getId())).thenReturn(List.of(active, deleted));
        when(vmRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        DecommissionRecord saved = buildRecord(activeServer, "DELETED", null, 1);
        when(recordRepo.save(any())).thenReturn(saved);

        DecommissionRequest req = new DecommissionRequest("EOL", "DELETED", null, null, "123456");
        service.decommission(activeServer.getId(), req, admin);

        // Only the active VM should have been saved (deleted VM is skipped)
        verify(vmRepo, times(1)).save(any());
    }

    // -------------------------------------------------------
    // MIGRATED disposition
    // -------------------------------------------------------

    @Test
    void decommission_migrated_vmsMovedToTargetServer() throws Exception {
        PhysicalServer target = serverWithStatus(ServerStatus.ACTIVE, "srv-target");
        doNothing().when(mfaService).verifyTotpOrThrow(any(), eq("123456"));
        when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));
        when(serverRepo.findById(target.getId())).thenReturn(Optional.of(target));

        VirtualMachine vm = vmWithStatus(VmStatus.ACTIVE, "vm-to-migrate");
        when(vmRepo.findByPhysicalServerId(activeServer.getId())).thenReturn(List.of(vm));
        when(vmRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        DecommissionRecord saved = buildRecord(activeServer, "MIGRATED", target, 1);
        when(recordRepo.save(any())).thenReturn(saved);

        DecommissionRequest req = new DecommissionRequest(
            "Hardware refresh", "MIGRATED", target.getId(), null, "123456");
        DecommissionRecordDto result = service.decommission(activeServer.getId(), req, admin);

        assertThat(vm.getPhysicalServer()).isEqualTo(target);
        assertThat(vm.getStatus()).isEqualTo(VmStatus.SUSPENDED);
        assertThat(result.vmDisposition()).isEqualTo("MIGRATED");
    }

    @Test
    void decommission_migrated_targetSameAsSource_throwsBadRequest() throws Exception {
        doNothing().when(mfaService).verifyTotpOrThrow(any(), eq("123456"));
        when(serverRepo.findById(activeServer.getId()))
            .thenReturn(Optional.of(activeServer));

        DecommissionRequest req = new DecommissionRequest(
            "EOL", "MIGRATED", activeServer.getId(), null, "123456");

        assertThatThrownBy(() -> service.decommission(activeServer.getId(), req, admin))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST));
    }

    // -------------------------------------------------------
    // getHistory
    // -------------------------------------------------------

    @Test
    void getHistory_returnsRecordsForServer() throws Exception {
        when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));
        DecommissionRecord r = buildRecord(activeServer, "DELETED", null, 0);
        when(recordRepo.findByServerIdOrderByCreatedAtDesc(activeServer.getId()))
            .thenReturn(List.of(r));

        List<DecommissionRecordDto> result = service.getHistory(activeServer.getId());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).serverId()).isEqualTo(activeServer.getId());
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
        setField(s, "id", UUID.randomUUID());
        return s;
    }

    private VirtualMachine vmWithStatus(VmStatus status, String name) throws Exception {
        VirtualMachine vm = VirtualMachine.builder()
            .physicalServer(activeServer)
            .name(name)
            .type(VmType.VM)
            .status(status)
            .build();
        setField(vm, "id", UUID.randomUUID());
        return vm;
    }

    private DecommissionRecord buildRecord(PhysicalServer server, String disposition,
                                            PhysicalServer target, int vmsAffected) {
        return DecommissionRecord.builder()
            .server(server)
            .reason("test")
            .vmDisposition(disposition)
            .targetServer(target)
            .vmsAffected(vmsAffected)
            .decommissionedBy(admin)
            .mfaVerified(true)
            .build();
    }

    private void setField(Object obj, String fieldName, Object value) throws Exception {
        Field f = obj.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(obj, value);
    }
}
