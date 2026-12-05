package bg.assetmanager.service.lifecycle;

import bg.assetmanager.domain.server.*;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.exception.InvalidStateTransitionException;
import bg.assetmanager.exception.MfaRequiredException;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.repository.server.ServerStatusTransitionRepository;
import bg.assetmanager.repository.server.VirtualMachineRepository;
import bg.assetmanager.service.security.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.statemachine.StateMachine;
import org.springframework.statemachine.access.StateMachineAccess;
import org.springframework.statemachine.access.StateMachineAccessor;
import org.springframework.statemachine.config.StateMachineFactory;
import org.springframework.statemachine.state.State;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit тестове за ServerStateService.
 *
 * Покриват:
 * - MFA изискване за DECOMMISSION
 * - Бизнес правила (активни VM при decommission)
 * - Странични ефекти (автоматично спиране на VM при MAINTENANCE)
 * - Невалидни преходи
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ServerStateService")
class ServerStateServiceTest {

    @Mock PhysicalServerRepository serverRepository;
    @Mock VirtualMachineRepository vmRepository;
    @Mock ServerStatusTransitionRepository transitionRepository;
    @Mock AuditService auditService;

    @Mock StateMachineFactory<ServerStatus, ServerEvent> stateMachineFactory;
    @Mock StateMachine<ServerStatus, ServerEvent> stateMachine;
    @Mock StateMachineAccessor<ServerStatus, ServerEvent> smAccessor;
    @Mock State<ServerStatus, ServerEvent> smState;

    @InjectMocks
    ServerStateService serverStateService;

    private User admin;
    private PhysicalServer server;

    @BeforeEach
    void setUp() {
        admin = User.builder()
            .id(UUID.randomUUID())
            .username("admin")
            .build();

        server = PhysicalServer.builder()
            .id(UUID.randomUUID())
            .hostname("SRV-TEST-01")
            .status(ServerStatus.ACTIVE)
            .build();
    }

    // -------------------------------------------------------
    // Helper: State Machine mock, който симулира успешен преход
    // -------------------------------------------------------
    @SuppressWarnings("unchecked")
    private void mockSuccessfulTransition(ServerStatus resultStatus) {
        when(stateMachineFactory.getStateMachine(anyString())).thenReturn(stateMachine);
        when(stateMachine.getStateMachineAccessor()).thenReturn(smAccessor);
        doAnswer(inv -> {
            Consumer<StateMachineAccess<ServerStatus, ServerEvent>> consumer = inv.getArgument(0);
            StateMachineAccess<ServerStatus, ServerEvent> access = mock(StateMachineAccess.class);
            consumer.accept(access);
            return null;
        }).when(smAccessor).doWithAllRegions(any());
        when(stateMachine.sendEvent(any(Message.class))).thenReturn(true);
        when(stateMachine.getState()).thenReturn(smState);
        when(smState.getId()).thenReturn(resultStatus);
        when(serverRepository.save(any())).thenReturn(server);
        when(transitionRepository.save(any())).thenReturn(null);
    }

    // -------------------------------------------------------
    // MFA изисквания
    // -------------------------------------------------------

    @Nested
    @DisplayName("MFA requirement")
    class MfaRequirementTests {

        @Test
        @DisplayName("DECOMMISSION без MFA хвърля MfaRequiredException")
        void decommissionWithoutMfa_throwsMfaRequired() {
            when(serverRepository.findById(server.getId())).thenReturn(Optional.of(server));

            assertThatThrownBy(() ->
                serverStateService.applyEvent(server.getId(), ServerEvent.DECOMMISSION,
                    admin, false, null)
            ).isInstanceOf(MfaRequiredException.class)
             .hasMessageContaining("DECOMMISSION");
        }

        @Test
        @DisplayName("ACTIVATE без MFA е разрешено")
        void activateWithoutMfa_isAllowed() {
            server.setStatus(ServerStatus.INSTALLED);
            when(serverRepository.findById(server.getId())).thenReturn(Optional.of(server));
            mockSuccessfulTransition(ServerStatus.ACTIVE);

            assertThatNoException().isThrownBy(() ->
                serverStateService.applyEvent(server.getId(), ServerEvent.ACTIVATE,
                    admin, false, null)
            );
        }
    }

    // -------------------------------------------------------
    // Бизнес правила — decommission
    // -------------------------------------------------------

    @Nested
    @DisplayName("Business rules — decommission")
    class DecommissionRulesTests {

        @Test
        @DisplayName("DECOMMISSION с активни VM хвърля грешка с CONFLICT съобщение")
        void decommissionWithActiveVms_throwsConflict() {
            when(serverRepository.findById(server.getId())).thenReturn(Optional.of(server));
            when(vmRepository.existsByPhysicalServerIdAndStatusIn(
                eq(server.getId()), anyList())
            ).thenReturn(true);

            assertThatThrownBy(() ->
                serverStateService.applyEvent(server.getId(), ServerEvent.DECOMMISSION,
                    admin, true, null)
            ).hasMessageContaining("active VMs");
        }

        @Test
        @DisplayName("DECOMMISSION без активни VM с MFA е успешен")
        void decommissionWithoutActiveVms_andMfa_succeeds() {
            when(serverRepository.findById(server.getId())).thenReturn(Optional.of(server));
            when(vmRepository.existsByPhysicalServerIdAndStatusIn(
                eq(server.getId()), anyList())
            ).thenReturn(false);
            mockSuccessfulTransition(ServerStatus.DECOMMISSIONED);

            assertThatNoException().isThrownBy(() ->
                serverStateService.applyEvent(server.getId(), ServerEvent.DECOMMISSION,
                    admin, true, "Annual decommission")
            );
        }
    }

    // -------------------------------------------------------
    // Странични ефекти — MAINTENANCE
    // -------------------------------------------------------

    @Nested
    @DisplayName("Side effects — MAINTENANCE")
    class MaintenanceSideEffectsTests {

        @Test
        @DisplayName("START_MAINTENANCE автоматично спира ACTIVE VM")
        void startMaintenance_autoSuspendsActiveVms() {
            when(serverRepository.findById(server.getId())).thenReturn(Optional.of(server));
            mockSuccessfulTransition(ServerStatus.MAINTENANCE);
            when(vmRepository.bulkUpdateStatus(
                eq(server.getId()), eq(VmStatus.ACTIVE), eq(VmStatus.SUSPENDED))
            ).thenReturn(3);

            serverStateService.applyEvent(server.getId(), ServerEvent.START_MAINTENANCE,
                admin, false, "Disk replacement");

            verify(vmRepository).bulkUpdateStatus(
                server.getId(), VmStatus.ACTIVE, VmStatus.SUSPENDED
            );
        }

        @Test
        @DisplayName("START_MAINTENANCE без VM не хвърля грешка")
        void startMaintenance_withNoVms_doesNotFail() {
            when(serverRepository.findById(server.getId())).thenReturn(Optional.of(server));
            mockSuccessfulTransition(ServerStatus.MAINTENANCE);
            when(vmRepository.bulkUpdateStatus(any(), any(), any())).thenReturn(0);

            assertThatNoException().isThrownBy(() ->
                serverStateService.applyEvent(server.getId(), ServerEvent.START_MAINTENANCE,
                    admin, false, null)
            );
        }

        @Test
        @DisplayName("FINISH_MAINTENANCE не автоматично resume-ва VM — само ръчно")
        void finishMaintenance_doesNotAutoResumeVms() {
            server.setStatus(ServerStatus.MAINTENANCE);
            when(serverRepository.findById(server.getId())).thenReturn(Optional.of(server));
            mockSuccessfulTransition(ServerStatus.ACTIVE);

            serverStateService.applyEvent(server.getId(), ServerEvent.FINISH_MAINTENANCE,
                admin, false, "Repair done");

            verify(vmRepository, never()).bulkUpdateStatus(any(), any(), any());
        }
    }

    // -------------------------------------------------------
    // State Machine — валидност на преходи
    // -------------------------------------------------------

    @Nested
    @DisplayName("State Machine transitions")
    class StateMachineTransitionTests {

        @Test
        @DisplayName("Невалиден event (State Machine не прави преход) → InvalidStateTransitionException")
        @SuppressWarnings("unchecked")
        void invalidEvent_throwsInvalidStateTransition() {
            // State Machine връща ACTIVE (без промяна) = невалиден event
            when(serverRepository.findById(server.getId())).thenReturn(Optional.of(server));
            when(stateMachineFactory.getStateMachine(anyString())).thenReturn(stateMachine);
            when(stateMachine.getStateMachineAccessor()).thenReturn(smAccessor);
            doAnswer(inv -> {
                Consumer<StateMachineAccess<ServerStatus, ServerEvent>> c = inv.getArgument(0);
                c.accept(mock(StateMachineAccess.class));
                return null;
            }).when(smAccessor).doWithAllRegions(any());
            when(stateMachine.sendEvent(any(Message.class))).thenReturn(false);
            when(stateMachine.getState()).thenReturn(smState);
            when(smState.getId()).thenReturn(ServerStatus.ACTIVE); // няма промяна

            assertThatThrownBy(() ->
                serverStateService.applyEvent(server.getId(), ServerEvent.ORDER,
                    admin, false, null)
            ).isInstanceOf(InvalidStateTransitionException.class);
        }

        @Test
        @DisplayName("Server не е намерен → NOT_FOUND")
        void serverNotFound_throwsNotFound() {
            UUID unknownId = UUID.randomUUID();
            when(serverRepository.findById(unknownId)).thenReturn(Optional.empty());

            assertThatThrownBy(() ->
                serverStateService.applyEvent(unknownId, ServerEvent.ACTIVATE,
                    admin, false, null)
            ).hasMessageContaining("not found");
        }
    }
}
