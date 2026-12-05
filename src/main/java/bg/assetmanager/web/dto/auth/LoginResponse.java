package bg.assetmanager.web.dto.auth;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoginResponse(
    boolean mfaRequired,
    UUID userId,          // само при mfaRequired=true
    String accessToken,
    String refreshToken
) {
    public static LoginResponse mfaRequired(UUID userId) {
        return new LoginResponse(true, userId, null, null);
    }

    public static LoginResponse success(String accessToken, String refreshToken) {
        return new LoginResponse(false, null, accessToken, refreshToken);
    }
}
