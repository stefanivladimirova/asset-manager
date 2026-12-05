package bg.assetmanager.config;

import bg.assetmanager.domain.server.ServerEvent;
import bg.assetmanager.domain.server.ServerStatus;
import org.springframework.context.annotation.Configuration;
import org.springframework.statemachine.config.EnableStateMachineFactory;
import org.springframework.statemachine.config.StateMachineConfigurerAdapter;
import org.springframework.statemachine.config.builders.StateMachineStateConfigurer;
import org.springframework.statemachine.config.builders.StateMachineTransitionConfigurer;

import java.util.EnumSet;

/**
 * Дефинира всички валидни преходи между статусите на физически сървър.
 * Използваме Factory (не единичен singleton bean), за да може всеки сървър
 * да има собствен изолиран State Machine instance.
 */
@Configuration
@EnableStateMachineFactory
public class StateMachineConfig extends StateMachineConfigurerAdapter<ServerStatus, ServerEvent> {

    @Override
    public void configure(StateMachineStateConfigurer<ServerStatus, ServerEvent> states) throws Exception {
        states
            .withStates()
            .initial(ServerStatus.REQUESTED)
            .states(EnumSet.allOf(ServerStatus.class))
            .end(ServerStatus.DECOMMISSIONED);
    }

    @Override
    public void configure(StateMachineTransitionConfigurer<ServerStatus, ServerEvent> transitions) throws Exception {
        transitions
            // --- Procurement flow ---
            .withExternal()
                .source(ServerStatus.REQUESTED).target(ServerStatus.APPROVED)
                .event(ServerEvent.APPROVE)
                .and()
            .withExternal()
                .source(ServerStatus.APPROVED).target(ServerStatus.ORDERED)
                .event(ServerEvent.ORDER)
                .and()
            .withExternal()
                .source(ServerStatus.ORDERED).target(ServerStatus.DELIVERED)
                .event(ServerEvent.DELIVER)
                .and()
            .withExternal()
                .source(ServerStatus.DELIVERED).target(ServerStatus.INSTALLED)
                .event(ServerEvent.INSTALL)
                .and()
            .withExternal()
                .source(ServerStatus.INSTALLED).target(ServerStatus.ACTIVE)
                .event(ServerEvent.ACTIVATE)
                .and()

            // --- Operational ---
            .withExternal()
                .source(ServerStatus.ACTIVE).target(ServerStatus.MAINTENANCE)
                .event(ServerEvent.START_MAINTENANCE)
                .and()
            .withExternal()
                .source(ServerStatus.MAINTENANCE).target(ServerStatus.ACTIVE)
                .event(ServerEvent.FINISH_MAINTENANCE)
                .and()
            .withExternal()
                .source(ServerStatus.ACTIVE).target(ServerStatus.SUSPENDED)
                .event(ServerEvent.SUSPEND)
                .and()
            .withExternal()
                .source(ServerStatus.SUSPENDED).target(ServerStatus.ACTIVE)
                .event(ServerEvent.RESUME)
                .and()

            // --- Decommission (от ACTIVE или SUSPENDED) ---
            .withExternal()
                .source(ServerStatus.ACTIVE).target(ServerStatus.DECOMMISSIONED)
                .event(ServerEvent.DECOMMISSION)
                .and()
            .withExternal()
                .source(ServerStatus.SUSPENDED).target(ServerStatus.DECOMMISSIONED)
                .event(ServerEvent.DECOMMISSION);
    }
}
