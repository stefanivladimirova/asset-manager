package bg.assetmanager.web.dto.auth;

public record MeResponse(
        String id,
        String username,
        String email,
        String fullName,
        String department,
        boolean mfaEnabled
) {}
