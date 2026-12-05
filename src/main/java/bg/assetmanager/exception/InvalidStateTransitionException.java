package bg.assetmanager.exception;

import bg.assetmanager.domain.server.ServerEvent;
import bg.assetmanager.domain.server.ServerStatus;

public class InvalidStateTransitionException extends RuntimeException {

    public InvalidStateTransitionException(ServerStatus from, ServerEvent event) {
        super(String.format(
            "Cannot apply event '%s' to server in status '%s'", event, from
        ));
    }
}
