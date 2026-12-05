package bg.assetmanager.web.dto.auth;

public record MfaSetupResponse(String secret, String qrCodeUri, String manualEntryKey) {}
