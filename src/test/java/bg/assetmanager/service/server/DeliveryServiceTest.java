package bg.assetmanager.service.server;

import bg.assetmanager.domain.server.*;
import bg.assetmanager.domain.user.*;
import bg.assetmanager.repository.server.*;
import bg.assetmanager.service.lifecycle.ServerStateService;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.web.dto.server.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("DeliveryService")
class DeliveryServiceTest {

    @Mock PhysicalServerRepository serverRepo;
    @Mock DeliveryDocumentRepository docRepo;
    @Mock ServerHardwareHistoryRepository hwHistoryRepo;
    @Mock ServerStateService stateService;
    @Mock InventoryNumberGenerator inventoryNumberGenerator;
    @Mock AuditService auditService;

    @InjectMocks DeliveryService service;

    private User warehouse;
    private PhysicalServer orderedServer;
    private PhysicalServer deliveredServer;
    private PhysicalServer installedServer;

    @BeforeEach
    @SuppressWarnings("java:S2925")
    void setUp() throws Exception {
        warehouse = User.builder()
            .id(UUID.randomUUID())
            .username("warehouse_user")
            .build();

        orderedServer = serverWithStatus(ServerStatus.ORDERED, "srv-01");
        deliveredServer = serverWithStatus(ServerStatus.DELIVERED, "srv-02");
        installedServer = serverWithStatus(ServerStatus.INSTALLED, "srv-03");
    }

    // -------------------------------------------------------
    // recordDelivery
    // -------------------------------------------------------

    @Nested
    @DisplayName("recordDelivery")
    class RecordDeliveryTests {

        @Test
        @DisplayName("успешна доставка — назначава inventory number, snapshot hardware, преминава в DELIVERED")
        void recordDelivery_success() throws Exception {
            when(serverRepo.findById(orderedServer.getId())).thenReturn(Optional.of(orderedServer));
            when(inventoryNumberGenerator.generate()).thenReturn("INV-2026-0001");
            when(serverRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            PhysicalServer delivered = serverWithStatus(ServerStatus.DELIVERED, "srv-01");
            delivered.setInventoryNumber("INV-2026-0001");
            when(stateService.applyEvent(eq(orderedServer.getId()), eq(ServerEvent.DELIVER), any(), anyBoolean(), any()))
                .thenReturn(delivered);

            RecordDeliveryRequest req = new RecordDeliveryRequest(
                "SN-12345", "ACC-001", LocalDate.of(2026, 11, 1),
                LocalDate.of(2029, 11, 1), new BigDecimal("15000.00"), 5,
                "Dell BG", "Dell", "PowerEdge R740",
                "2x Intel Xeon Gold 6230", 128, "2x 1.92TB SSD", null, null,
                "Сграда A", "Стая 101",
                List.of(new RecordDeliveryRequest.DocumentAttachment("INVOICE",
                    "https://storage.bg/invoice.pdf", "Фактура")),
                "Доставено по поръчка PO-001"
            );

            ServerDetailResponse result = service.recordDelivery(orderedServer.getId(), req, warehouse);

            assertThat(result.inventoryNumber()).isEqualTo("INV-2026-0001");
            assertThat(result.status()).isEqualTo(ServerStatus.DELIVERED);

            verify(inventoryNumberGenerator).generate();
            verify(hwHistoryRepo, atLeastOnce()).save(any(ServerHardwareHistory.class));
            verify(docRepo).save(any(DeliveryDocument.class));
            verify(stateService).applyEvent(orderedServer.getId(), ServerEvent.DELIVER, warehouse, false,
                "Delivery recorded. Inventory: INV-2026-0001");
            verify(auditService).logEvent(eq("SERVER"), any(), eq("DELIVERY_RECORDED"), eq(warehouse), isNull(), eq(false), any());
        }

        @Test
        @DisplayName("не преназначава inventory number ако вече е зададен")
        void recordDelivery_doesNotOverwriteExistingInventoryNumber() throws Exception {
            orderedServer.setInventoryNumber("INV-2025-9999");
            when(serverRepo.findById(orderedServer.getId())).thenReturn(Optional.of(orderedServer));
            when(serverRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            PhysicalServer delivered = serverWithStatus(ServerStatus.DELIVERED, "srv-01");
            delivered.setInventoryNumber("INV-2025-9999");
            when(stateService.applyEvent(any(), any(), any(), anyBoolean(), any())).thenReturn(delivered);

            RecordDeliveryRequest req = new RecordDeliveryRequest(
                "SN-XYZ", null, LocalDate.now(), null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null);

            service.recordDelivery(orderedServer.getId(), req, warehouse);

            verify(inventoryNumberGenerator, never()).generate();
        }

        @Test
        @DisplayName("сървър не е ORDERED → CONFLICT")
        void recordDelivery_wrongStatus_throwsConflict() {
            when(serverRepo.findById(deliveredServer.getId())).thenReturn(Optional.of(deliveredServer));

            RecordDeliveryRequest req = new RecordDeliveryRequest(
                "SN-XYZ", null, LocalDate.now(), null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null);

            assertThatThrownBy(() -> service.recordDelivery(deliveredServer.getId(), req, warehouse))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("ORDERED");
        }

        @Test
        @DisplayName("без документи — не извиква docRepo.save")
        void recordDelivery_withoutDocuments_noDocSave() throws Exception {
            when(serverRepo.findById(orderedServer.getId())).thenReturn(Optional.of(orderedServer));
            when(inventoryNumberGenerator.generate()).thenReturn("INV-2026-0002");
            when(serverRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            PhysicalServer delivered = serverWithStatus(ServerStatus.DELIVERED, "srv-01");
            delivered.setInventoryNumber("INV-2026-0002");
            when(stateService.applyEvent(any(), any(), any(), anyBoolean(), any())).thenReturn(delivered);

            RecordDeliveryRequest req = new RecordDeliveryRequest(
                "SN-456", null, LocalDate.now(), null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null);

            service.recordDelivery(orderedServer.getId(), req, warehouse);

            verify(docRepo, never()).save(any());
        }
    }

    // -------------------------------------------------------
    // recordInstallation
    // -------------------------------------------------------

    @Nested
    @DisplayName("recordInstallation")
    class RecordInstallationTests {

        @Test
        @DisplayName("успешна инсталация — актуализира местоположение, преминава в INSTALLED")
        void recordInstallation_success() throws Exception {
            when(serverRepo.findById(deliveredServer.getId())).thenReturn(Optional.of(deliveredServer));
            when(serverRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            PhysicalServer installed = serverWithStatus(ServerStatus.INSTALLED, "srv-02");
            installed.setLocationBuilding("Сграда А");
            installed.setLocationRoom("Сървърна зала");
            when(stateService.applyEvent(eq(deliveredServer.getId()), eq(ServerEvent.INSTALL), any(), anyBoolean(), any()))
                .thenReturn(installed);

            RecordInstallationRequest req = new RecordInstallationRequest(
                "ул. Иван Вазов 1", "Сграда А", "Сървърна зала",
                "RACK-01", "U42", "10.0.1.10", "10.0.1.200",
                "VMware ESXi 8.0", "https://idrac.internal", "https://zabbix.internal/host/42",
                "Инсталирано и пуснато за тест"
            );

            ServerDetailResponse result = service.recordInstallation(deliveredServer.getId(), req, warehouse);

            assertThat(result.status()).isEqualTo(ServerStatus.INSTALLED);
            verify(stateService).applyEvent(deliveredServer.getId(), ServerEvent.INSTALL, warehouse, false,
                "Инсталирано и пуснато за тест");
            verify(auditService).logEvent(eq("SERVER"), any(), eq("INSTALLATION_RECORDED"), eq(warehouse), isNull(), eq(false), any());
        }

        @Test
        @DisplayName("сървър не е DELIVERED → CONFLICT")
        void recordInstallation_wrongStatus_throwsConflict() {
            when(serverRepo.findById(installedServer.getId())).thenReturn(Optional.of(installedServer));

            assertThatThrownBy(() ->
                service.recordInstallation(installedServer.getId(),
                    new RecordInstallationRequest(null, null, null, null, null, null, null, null, null, null, null),
                    warehouse))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("DELIVERED");
        }
    }

    // -------------------------------------------------------
    // activate
    // -------------------------------------------------------

    @Nested
    @DisplayName("activate")
    class ActivateTests {

        @Test
        @DisplayName("успешна активация — INSTALLED → ACTIVE")
        void activate_success() throws Exception {
            when(serverRepo.findById(installedServer.getId())).thenReturn(Optional.of(installedServer));

            PhysicalServer active = serverWithStatus(ServerStatus.ACTIVE, "srv-03");
            when(stateService.applyEvent(eq(installedServer.getId()), eq(ServerEvent.ACTIVATE), any(), anyBoolean(), any()))
                .thenReturn(active);

            ServerDetailResponse result = service.activate(installedServer.getId(), "Готов за продукция", warehouse);

            assertThat(result.status()).isEqualTo(ServerStatus.ACTIVE);
            verify(stateService).applyEvent(installedServer.getId(), ServerEvent.ACTIVATE, warehouse, false,
                "Готов за продукция");
            verify(auditService).logEvent(eq("SERVER"), any(), eq("ACTIVATED"), eq(warehouse), isNull(), eq(false), any());
        }

        @Test
        @DisplayName("сървър не е INSTALLED → CONFLICT")
        void activate_wrongStatus_throwsConflict() {
            when(serverRepo.findById(orderedServer.getId())).thenReturn(Optional.of(orderedServer));

            assertThatThrownBy(() -> service.activate(orderedServer.getId(), null, warehouse))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("INSTALLED");
        }

        @Test
        @DisplayName("activate без notes използва default съобщение")
        void activate_nullNotes_usesDefault() throws Exception {
            when(serverRepo.findById(installedServer.getId())).thenReturn(Optional.of(installedServer));

            PhysicalServer active = serverWithStatus(ServerStatus.ACTIVE, "srv-03");
            when(stateService.applyEvent(any(), any(), any(), anyBoolean(), any())).thenReturn(active);

            service.activate(installedServer.getId(), null, warehouse);

            verify(stateService).applyEvent(any(), any(), any(), anyBoolean(), eq("Server activated"));
        }
    }

    // -------------------------------------------------------
    // getDocuments
    // -------------------------------------------------------

    @Test
    @DisplayName("getDocuments — връща документите за сървъра")
    void getDocuments_returnsList() {
        when(serverRepo.findById(orderedServer.getId())).thenReturn(Optional.of(orderedServer));
        when(docRepo.findByServerId(orderedServer.getId())).thenReturn(List.of());

        List<DeliveryDocumentDto> docs = service.getDocuments(orderedServer.getId());

        assertThat(docs).isEmpty();
    }

    // -------------------------------------------------------
    // Helper
    // -------------------------------------------------------

    private PhysicalServer serverWithStatus(ServerStatus status, String hostname) throws Exception {
        PhysicalServer s = PhysicalServer.builder()
            .hostname(hostname)
            .status(status)
            .build();
        // Assign a UUID since @GeneratedValue won't fire outside JPA context
        Field idField = PhysicalServer.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(s, UUID.randomUUID());
        return s;
    }
}
