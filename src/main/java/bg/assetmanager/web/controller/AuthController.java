package bg.assetmanager.web.controller;

import bg.assetmanager.domain.user.User;
import bg.assetmanager.service.security.AuthService;
import bg.assetmanager.service.security.MfaService;
import bg.assetmanager.web.dto.auth.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final MfaService mfaService;

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(authService.login(request, getClientIp(httpRequest)));
    }

    @PostMapping("/login/mfa")
    public ResponseEntity<LoginResponse> loginWithMfa(
            @Valid @RequestBody MfaLoginRequest request,
            HttpServletRequest httpRequest) {
        mfaService.verifyTotpOrThrow(request.userId(), request.totpCode());
        return ResponseEntity.ok(authService.loginWithMfa(request, getClientIp(httpRequest)));
    }

    @PostMapping("/refresh")
    public ResponseEntity<TokenRefreshResponse> refresh(
            @Valid @RequestBody TokenRefreshRequest request) {
        return ResponseEntity.ok(authService.refreshToken(request.refreshToken()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal User user) {
        authService.logout(user.getId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/mfa/setup")
    public ResponseEntity<MfaSetupResponse> setupMfa(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(mfaService.generateSetup(user));
    }

    @PostMapping("/mfa/enable")
    public ResponseEntity<Void> enableMfa(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody MfaEnableRequest request) {
        mfaService.enableMfa(user, request.totpCode());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/mfa/disable")
    public ResponseEntity<Void> disableMfa(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody MfaEnableRequest request) {
        mfaService.disableMfa(user, request.totpCode());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<MeResponse> me(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(new MeResponse(
                user.getId().toString(),
                user.getUsername(),
                user.getEmail(),
                user.getFullName(),
                user.getDepartment(),
                user.isMfaEnabled()
        ));
    }

    private String getClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
