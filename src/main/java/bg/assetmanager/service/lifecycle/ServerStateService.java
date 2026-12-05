package bg.assetmanager.service.lifecycle;

import bg.assetmanager.domain.server.*;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.exception.InvalidStateTransitionException;
import bg.assetmanager.exception.MfaRequiredException;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.repository.server.ServerStatusTransitionRepository;
import bg.assetmanager.repository.server.VirtualMachineRepository;
import bg.assetmanager.service.notification.NotificationService;
import bg.assetmanager.service.security.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.statemachine.StateMachine;
import org.springframework.statemachine.config.StateMachineFactory;
import org.springframework.statemachine.support.DefaultStateMachineContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ServerStateService {

    // Операции, изискващи MFA re-verification
    private static final Set<ServerEvent> MFA_REQUIRED_EVENTS = Set.of(
        ServerEvent.DECOMMISSION
    );

    private final PhysicalServerRepository serverRepository;
    private final VirtualMachineRepository vmRepository;
    private final ServerStatusTransitionRepository transitionRepository;
    private final StateMachineFactory<ServerStatus, ServerEvent> stateMachineFactory;
    private final AuditService auditService;
    private final NotificationService notificationService;

    /**
     * Прилага event към сървър. Валидира прехода, изпълнява страничните ефекти
     * (напр. спиране на VM при MAINTENANCE) и записва историята.
     *
     * @param serverId    UUID на сървъра
     * @param event       събитието от ServerEvent enum
     * @param actor       потребителят, който изпълнява операцията
     * @param mfaVerified дали е потвърдена MFA за тази заявка
     * @param notes       незадължителна бележка
     */
    @Transactional
    public PhysicalServer applyEvent(UUID serverId, ServerEvent event, User actor,
                                     boolean mfaVerified, String notes) {
        PhysicalServer server = serverRepository.findById(serverId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Server not found: " + serverId));

        if (MFA_REQUIRED_EVENTS.contains(event) && !mfaVerified) {
            throw new MfaRequiredException(event.name());
        }

        ServerStatus fromStatus = server.getStatus();

        // --- Бизнес валидации преди прехода (преди State Machine) ---
        validateBusinessRules(server, event);

        ServerStatus toStatus = resolveTransition(fromStatus, event);

        // --- Прилагаме прехода ---
        server.setStatus(toStatus);
        serverRepository.save(server);

        // --- Странични ефекти ---
        applyStateEffects(server, event, fromStatus, toStatus);

        // --- Запис в история ---
        recordTransition(server, fromStatus, toStatus, event, actor, mfaVerified, notes);

        auditService.logChange(
            "SERVER", serverId.toString(),
            "STATUS_CHANGE", actor, null, mfaVerified,
            fromStatus.name(), toStatus.name()
        );

        log.info("Server {} transitioned {} -> {} by {}", server.getHostname(),
            fromStatus, toStatus, actor.getUsername());

        return server;
    }

    /**
     * Използва Spring State Machine за да провери дали преходът е валиден
     * и да върне целевия статус.
     */
    private ServerStatus resolveTransition(ServerStatus currentStatus, ServerEvent event) {
        StateMachine<ServerStatus, ServerEvent> sm = buildStateMachine(currentStatus);

        sm.sendEvent(org.springframework.messaging.support.MessageBuilder
            .withPayload(event).build());

        ServerStatus resultStatus = sm.getState().getId();

        if (resultStatus == currentStatus) {
            // State Machine не е направила преход — невалиден event за текущото състояние
            throw new InvalidStateTransitionException(currentStatus, event);
        }

        return resultStatus;
    }

    /**
     * Бизнес правила, независими от State Machine.
     */
    private void validateBusinessRules(PhysicalServer server, ServerEvent event) {
        if (event == ServerEvent.DECOMMISSION) {
            // Не може да се бракува сървър с активни VM — МП изискване
            boolean hasActiveVms = vmRepository.existsByPhysicalServerIdAndStatusIn(
                server.getId(),
                List.of(VmStatus.ACTIVE, VmStatus.CREATING)
            );
            if (hasActiveVms) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot decommission server with active VMs. Migrate or stop all VMs first.");
            }
        }
    }

    /**
     * Странични ефекти при определени преходи.
     * Напр. при START_MAINTENANCE → автоматично спиране на всички ACTIVE VM (МП изискване).
     */
    private void applyStateEffects(PhysicalServer server, ServerEvent event,
                                   ServerStatus from, ServerStatus to) {
        if (event == ServerEvent.START_MAINTENANCE) {
            List<VirtualMachine> activeVms = vmRepository.findByPhysicalServerIdAndStatus(
                server.getId(), VmStatus.ACTIVE
            );
            int suspended = vmRepository.bulkUpdateStatus(
                server.getId(), VmStatus.ACTIVE, VmStatus.SUSPENDED
            );
            if (suspended > 0) {
                log.info("Auto-suspended {} VMs on server {} due to MAINTENANCE", suspended, server.getHostname());
                auditService.logEvent(
                    "SERVER", server.getId().toString(),
                    "VMS_AUTO_SUSPENDED", null, null, false,
                    String.format("Auto-suspended %d VM(s) due to server entering MAINTENANCE", suspended)
                );
                // Notify each affected VM owner
                for (VirtualMachine vm : activeVms) {
                    if (vm.getAssignedUser() != null) {
                        notificationService.send(
                            vm.getAssignedUser(),
                            "VM suspended — server maintenance",
                            String.format("Your VM \"%s\" on server %s has been automatically suspended because the server entered maintenance.",
                                vm.getName(), server.getHostname())
                        );
                    }
                }
            }
        }

        if (event == ServerEvent.FINISH_MAINTENANCE) {
            // При приключване на поддръжка VM остават SUSPENDED — системният администратор
            // ги активира ръчно след проверка. Не автоматизираме resume.
            log.debug("Server {} returned to ACTIVE. Suspended VMs require manual resume.", server.getHostname());
        }
    }

    private void recordTransition(PhysicalServer server, ServerStatus from, ServerStatus to,
                                  ServerEvent event, User actor, boolean mfaVerified, String notes) {
        ServerStatusTransition transition = ServerStatusTransition.builder()
            .server(server)
            .fromStatus(from)
            .toStatus(to)
            .triggerEvent(event.name())
            .triggeredBy(actor)
            .mfaVerified(mfaVerified)
            .notes(notes)
            .build();
        transitionRepository.save(transition);
    }

    /**
     * Изгражда изолиран State Machine instance с текущото състояние на сървъра.
     */
    private StateMachine<ServerStatus, ServerEvent> buildStateMachine(ServerStatus currentStatus) {
        StateMachine<ServerStatus, ServerEvent> sm =
            stateMachineFactory.getStateMachine(UUID.randomUUID().toString());

        sm.stop();

        sm.getStateMachineAccessor()
            .doWithAllRegions(accessor ->
                accessor.resetStateMachine(
                    new DefaultStateMachineContext<>(currentStatus, null, null, null)
                )
            );

        sm.start();

        return sm;
    }

    /**
     * Връща пълната история на преходите за даден сървър.
     */
    public List<ServerStatusTransition> getTransitionHistory(UUID serverId) {
        serverRepository.findById(serverId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Server not found: " + serverId));
        return transitionRepository.findByServerIdOrderByCreatedAtDesc(serverId);
    }
}
