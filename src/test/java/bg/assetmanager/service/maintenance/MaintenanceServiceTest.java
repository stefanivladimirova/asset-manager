package bg.assetmanager.service.maintenance;

import bg.assetmanager.domain.maintenance.MaintenanceWindow;
import bg.assetmanager.domain.server.*;
import bg.assetmanager.domain.user.*;
import bg.assetmanager.repository.maintenance.MaintenanceWindowRepository;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.repository.server.ServerHardwareHistoryRepository;
import bg.assetmanager.repository.user.UserRepository;
import bg.assetmanager.service.lifecycle.ServerStateService;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.web.dto.maintenance.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MaintenanceServiceTest {

    @Mock MaintenanceWindowRepository maintenanceRepo;
    @Mock PhysicalServerRepository serverRepo;
    @Mock ServerHardwareHistoryRepository hwHistoryRepo;
    @Mock UserRepository userRepo;
    @Mock ServerStateService stateService;
    @Mock AuditService auditService;

    @InjectMocks MaintenanceService service;

    private User admin;
    private User techUser;
    private PhysicalServer activeServer;

    @BeforeEach
    void setUp() throws Exception {
        admin    = userWithPermissions("admin", "MAINTENANCE_MANAGE", "HARDWARE_UPGRADE");
        techUser = userWithPermissions("tech",  "MAINTENANCE_MANAGE");
        activeServer = serverWithStatus(ServerStatus.ACTIVE, "srv-01");
    }

    // -------------------------------------------------------
    // schedule
    // -------------------------------------------------------

    @Test
    void schedule_missingPermission_throwsForbidden() {
        User noPerms = userWithPermissions("other");
        ScheduleMaintenanceRequest req = new ScheduleMaintenanceRequest(
            "PLANNED", "desc", Instant.now().plusSeconds(3600), null, null, null);

        assertThatThrownBy(() -> service.schedule(activeServer.getId(), req, noPerms))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void schedule_invalidType_throwsBadRequest() {
        when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));
        ScheduleMaintenanceRequest req = new ScheduleMaintenanceRequest(
            "INVALID_TYPE", "desc", Instant.now().plusSeconds(3600), null, null, null);

        assertThatThrownBy(() -> service.schedule(activeServer.getId(), req, admin))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void schedule_success_returnsDto() throws Exception {
        when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));
        ScheduleMaintenanceRequest req = new ScheduleMaintenanceRequest(
            "PLANNED", "Routine check", Instant.now().plusSeconds(3600), null, null, null);

        MaintenanceWindow saved = buildWindow(1L, activeServer, "PLANNED", "SCHEDULED");
        when(maintenanceRepo.save(any())).thenReturn(saved);

        MaintenanceWindowDto result = service.schedule(activeServer.getId(), req, admin);

        assertThat(result.status()).isEqualTo("SCHEDULED");
        assertThat(result.maintenanceType()).isEqualTo("PLANNED");
        verify(maintenanceRepo).save(any(MaintenanceWindow.class));
    }

    // -------------------------------------------------------
    // startMaintenance
    // -------------------------------------------------------

    @Test
    void startMaintenance_windowNotScheduled_throwsConflict() throws Exception {
        when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));
        MaintenanceWindow inProgress = buildWindow(2L, activeServer, "PLANNED", "IN_PROGRESS");
        when(maintenanceRepo.findById(2L)).thenReturn(Optional.of(inProgress));

        assertThatThrownBy(() -> service.startMaintenance(activeServer.getId(), 2L, null, admin))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void startMaintenance_success_triggersStateMachineAndSetsInProgress() throws Exception {
        when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));
        MaintenanceWindow scheduledWindow = buildWindow(3L, activeServer, "EMERGENCY", "SCHEDULED");
        when(maintenanceRepo.findById(3L)).thenReturn(Optional.of(scheduledWindow));
        when(maintenanceRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        MaintenanceWindowDto result = service.startMaintenance(activeServer.getId(), 3L, "urgent", admin);

        verify(stateService).applyEvent(eq(activeServer.getId()), eq(ServerEvent.START_MAINTENANCE),
            eq(admin), eq(false), anyString());
        assertThat(result.status()).isEqualTo("IN_PROGRESS");
        assertThat(result.actualStart()).isNotNull();
    }

    // -------------------------------------------------------
    // finishMaintenance
    // -------------------------------------------------------

    @Test
    void finishMaintenance_windowNotInProgress_throwsConflict() throws Exception {
        when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));
        MaintenanceWindow scheduled = buildWindow(4L, activeServer, "PLANNED", "SCHEDULED");
        when(maintenanceRepo.findById(4L)).thenReturn(Optional.of(scheduled));

        FinishMaintenanceRequest req = new FinishMaintenanceRequest("findings", "actions", null);
        assertThatThrownBy(() -> service.finishMaintenance(activeServer.getId(), 4L, req, admin))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void finishMaintenance_success_triggersStateMachineAndSetsCompleted() throws Exception {
        when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));
        MaintenanceWindow inProgress = buildWindow(5L, activeServer, "PLANNED", "IN_PROGRESS");
        when(maintenanceRepo.findById(5L)).thenReturn(Optional.of(inProgress));
        when(maintenanceRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        FinishMaintenanceRequest req = new FinishMaintenanceRequest(
            "RAM replaced successfully", "Replaced 32GB DDR4", "all good");
        MaintenanceWindowDto result = service.finishMaintenance(activeServer.getId(), 5L, req, admin);

        verify(stateService).applyEvent(eq(activeServer.getId()), eq(ServerEvent.FINISH_MAINTENANCE),
            eq(admin), eq(false), anyString());
        assertThat(result.status()).isEqualTo("COMPLETED");
        assertThat(result.findings()).isEqualTo("RAM replaced successfully");
        assertThat(result.actionsTaken()).isEqualTo("Replaced 32GB DDR4");
    }

    // -------------------------------------------------------
    // cancelMaintenance
    // -------------------------------------------------------

    @Test
    void cancelMaintenance_alreadyCompleted_throwsConflict() throws Exception {
        when(maintenanceRepo.findById(6L)).thenReturn(
            Optional.of(buildWindow(6L, activeServer, "PLANNED", "COMPLETED")));

        assertThatThrownBy(() -> service.cancelMaintenance(activeServer.getId(), 6L, admin))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void cancelMaintenance_success() throws Exception {
        MaintenanceWindow scheduled = buildWindow(7L, activeServer, "PLANNED", "SCHEDULED");
        when(maintenanceRepo.findById(7L)).thenReturn(Optional.of(scheduled));
        when(maintenanceRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        MaintenanceWindowDto result = service.cancelMaintenance(activeServer.getId(), 7L, admin);

        assertThat(result.status()).isEqualTo("CANCELLED");
    }

    // -------------------------------------------------------
    // recordHardwareUpgrade
    // -------------------------------------------------------

    @Test
    void recordHardwareUpgrade_missingPermission_throwsForbidden() {
        User noUpgrade = userWithPermissions("other", "MAINTENANCE_MANAGE");
        RecordHardwareUpgradeRequest req = new RecordHardwareUpgradeRequest(
            "UPGRADE", "RAM", "32GB", "64GB", new BigDecimal("500"), null);

        assertThatThrownBy(() -> service.recordHardwareUpgrade(activeServer.getId(), req, noUpgrade))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void recordHardwareUpgrade_success_savesHistoryEntry() throws Exception {
        when(serverRepo.findById(activeServer.getId())).thenReturn(Optional.of(activeServer));
        RecordHardwareUpgradeRequest req = new RecordHardwareUpgradeRequest(
            "UPGRADE", "RAM", "32GB", "64GB", new BigDecimal("800"), "Upgrade for more VMs");

        ServerHardwareHistory saved = ServerHardwareHistory.builder()
            .server(activeServer)
            .changeType("UPGRADE")
            .component("RAM")
            .oldValue("32GB")
            .newValue("64GB")
            .cost(new BigDecimal("800"))
            .performedBy(admin)
            .performedAt(Instant.now())
            .notes("Upgrade for more VMs")
            .build();
        setField(saved, "id", 42L);
        when(hwHistoryRepo.save(any())).thenReturn(saved);

        var result = service.recordHardwareUpgrade(activeServer.getId(), req, admin);

        assertThat(result.component()).isEqualTo("RAM");
        assertThat(result.newValue()).isEqualTo("64GB");
        verify(hwHistoryRepo).save(any(ServerHardwareHistory.class));
    }

    // -------------------------------------------------------
    // getWarrantyAlerts
    // -------------------------------------------------------

    @Test
    void getWarrantyAlerts_returnsExpiredAndUpcomingServers() throws Exception {
        PhysicalServer expiredServer = serverWithStatus(ServerStatus.ACTIVE, "srv-expired");
        setField(expiredServer, "warrantyExpiryDate", LocalDate.now().minusDays(5));
        setField(expiredServer, "inventoryNumber", "INV-2024-001");

        PhysicalServer soonServer = serverWithStatus(ServerStatus.ACTIVE, "srv-soon");
        setField(soonServer, "warrantyExpiryDate", LocalDate.now().plusDays(30));
        setField(soonServer, "inventoryNumber", "INV-2024-002");

        when(serverRepo.findServersWithWarrantyExpiringSoon(any(LocalDate.class)))
            .thenReturn(List.of(expiredServer, soonServer));

        List<WarrantyAlertDto> alerts = service.getWarrantyAlerts();

        assertThat(alerts).hasSize(2);
        assertThat(alerts.get(0).expired()).isTrue();
        assertThat(alerts.get(1).expired()).isFalse();
        assertThat(alerts.get(1).daysUntilExpiry()).isEqualTo(30);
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

    private MaintenanceWindow buildWindow(Long id, PhysicalServer server,
                                           String type, String status) throws Exception {
        MaintenanceWindow w = MaintenanceWindow.builder()
            .server(server)
            .maintenanceType(type)
            .scheduledStart(Instant.now().plusSeconds(3600))
            .status(status)
            .createdBy(admin)
            .build();
        setField(w, "id", id);
        if ("IN_PROGRESS".equals(status)) {
            w.setActualStart(Instant.now());
        }
        return w;
    }

    private <T> void setId(T obj, Object id) throws Exception {
        setField(obj, "id", id);
    }

    private <T> void setField(T obj, String fieldName, Object value) throws Exception {
        Field f = obj.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(obj, value);
    }
}
