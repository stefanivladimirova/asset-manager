package bg.assetmanager.exception;

public class MfaRequiredException extends RuntimeException {

    public MfaRequiredException(String operation) {
        super("MFA verification is required for operation: " + operation);
    }
}
