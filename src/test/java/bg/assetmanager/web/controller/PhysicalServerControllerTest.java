package bg.assetmanager.web.controller;

import bg.assetmanager.config.SecurityConfig;
import bg.assetmanager.domain.server.ServerEvent;
import bg.assetmanager.domain.server.ServerStatus;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.security.jwt.JwtAuthenticationFilter;
import bg.assetmanager.security.jwt.JwtTokenProvider;
import bg.assetmanager.security.rbac.AssetPermissionEvaluator;
import bg.assetmanager.service.server.PhysicalServerService;
import bg.assetmanager.web.dto.server.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import bg.assetmanager.repository.user.UserRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PhysicalServerController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
         JwtTokenProvider.class, AssetPermissionEvaluator.class})
@DisplayName("PhysicalServerController")
class PhysicalServerControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    @MockBean PhysicalServerService serverService;
    @MockBean UserRepository userRepository;

    private UUID serverId;
    private ServerSummaryResponse summary;
    private ServerDetailResponse detail;

    @BeforeEach
    void setUp() {
        serverId = UUID.randomUUID();

        summary = new ServerSummaryResponse(
            serverId, "SRV-PROD-01", "INV-2026-0001",
            ServerStatus.ACTIVE, "Dell", "PowerEdge R740", 256, 48, 7680,
            "София", "Зала 2", false, Instant.now()
        );

        detail = new ServerDetailResponse(
            serverId, "SRV-PROD-01", "INV-2026-0001", "ACC-9041",
            "8H92K13", ServerStatus.ACTIVE,
            "Dell", "PowerEdge R740",
            "2x Intel Xeon Gold 6248R", 256,
            "2x 480GB SSD (RAID 1) + 4x 4TB NVMe", 48, 7680,
            "NVIDIA RTX A4000", "2x 750W", "Proxmox VE 8.2",
            "София, Дейта Център", "Дейта Център", "Зала 2", "Rack B04", "U12-U13",
            "192.168.10.50", "85.14.22.101", "10.0.100.50",
            LocalDate.of(2024, 1, 15), LocalDate.of(2027, 1, 15),
            new BigDecimal("12000.00"), 5, new BigDecimal("150.00"), "Dell BG",
            new BigDecimal("2400.00"), new BigDecimal("7200.00"), false,
            null, null, "https://10.0.100.50", null, null, null,
            "SSH порт 2222", Instant.now(), Instant.now()
        );
    }

    @Test
    @DisplayName("GET /servers — без автентикация → 401")
    void listAll_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/servers"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(authorities = "SERVER_VIEW")
    @DisplayName("GET /servers — с SERVER_VIEW → 200 и списък")
    void listAll_authenticated_returns200() throws Exception {
        Page<ServerSummaryResponse> page = new PageImpl<>(List.of(summary));
        when(serverService.listAll(any())).thenReturn(page);

        mockMvc.perform(get("/servers"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].hostname").value("SRV-PROD-01"))
            .andExpect(jsonPath("$.content[0].status").value("ACTIVE"));
    }

    @Test
    @WithMockUser(authorities = "SERVER_VIEW")
    @DisplayName("GET /servers?status=ACTIVE — филтриране по статус")
    void listByStatus_returnsFiltered() throws Exception {
        Page<ServerSummaryResponse> page = new PageImpl<>(List.of(summary));
        when(serverService.listByStatus(eq(ServerStatus.ACTIVE), any())).thenReturn(page);

        mockMvc.perform(get("/servers").param("status", "ACTIVE"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].status").value("ACTIVE"));
    }

    @Test
    @WithMockUser(authorities = "SERVER_VIEW")
    @DisplayName("GET /servers/{id} — детайлен изглед с амортизация")
    void getById_returnsDetail() throws Exception {
        when(serverService.getById(serverId)).thenReturn(detail);

        mockMvc.perform(get("/servers/{id}", serverId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.hostname").value("SRV-PROD-01"))
            .andExpect(jsonPath("$.annualDepreciation").value(2400.00))
            .andExpect(jsonPath("$.currentBookValue").value(7200.00));
    }

    @Test
    @WithMockUser(authorities = "SERVER_CREATE")
    @DisplayName("POST /servers — създаване → 201")
    void create_returnsCreated() throws Exception {
        CreateServerRequest req = new CreateServerRequest(
            "SRV-NEW-01", "Dell", "R740",
            null, 128, null, null, null, null, null, null,
            null, null, null, null, null,
            null, null, null, null,
            null, null, null, null, null, null,
            null, null, null, null, null
        );
        when(serverService.create(any(), any())).thenReturn(detail);

        mockMvc.perform(post("/servers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.hostname").value("SRV-PROD-01"));
    }

    @Test
    @WithMockUser(authorities = "SERVER_VIEW")
    @DisplayName("POST /servers — без SERVER_CREATE → 403")
    void create_withoutPermission_returns403() throws Exception {
        CreateServerRequest req = new CreateServerRequest(
            "SRV-NEW-01", null, null, null, null, null, null, null, null, null, null,
            null, null, null, null, null,
            null, null, null, null,
            null, null, null, null, null, null,
            null, null, null, null, null
        );

        mockMvc.perform(post("/servers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "SERVER_LIFECYCLE")
    @DisplayName("POST /servers/{id}/transitions — ACTIVATE → 200")
    void applyTransition_activate_returns200() throws Exception {
        ServerTransitionRequest req = new ServerTransitionRequest(
            ServerEvent.ACTIVATE, "Конфигурацията е завършена", null
        );
        when(serverService.applyTransition(eq(serverId), any(), any(), any()))
            .thenReturn(detail);

        mockMvc.perform(post("/servers/{id}/transitions", serverId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    @WithMockUser(authorities = "SERVER_VIEW")
    @DisplayName("GET /servers/{id}/transitions — история на преходите")
    void getTransitionHistory_returnsList() throws Exception {
        List<TransitionHistoryEntry> history = List.of(
            new TransitionHistoryEntry(1L, ServerStatus.INSTALLED, ServerStatus.ACTIVE,
                ServerEvent.ACTIVATE, "admin", false, null, Instant.now())
        );
        when(serverService.getTransitionHistory(serverId)).thenReturn(history);

        mockMvc.perform(get("/servers/{id}/transitions", serverId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].triggerEvent").value("ACTIVATE"))
            .andExpect(jsonPath("$[0].triggeredByUsername").value("admin"));
    }
}
