package bg.assetmanager.service.security;

import bg.assetmanager.domain.user.RefreshToken;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.user.RefreshTokenRepository;
import bg.assetmanager.repository.user.UserRepository;
import bg.assetmanager.security.jwt.JwtTokenProvider;
import bg.assetmanager.web.dto.auth.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditService auditService;
    private final LoginAttemptService loginAttemptService;

    @Value("${app.jwt.refresh-token-expiration-ms}")
    private long refreshTokenExpirationMs;

    @Transactional
    public LoginResponse login(LoginRequest request, String ipAddress) {
        loginAttemptService.checkBlocked(request.username(), ipAddress);

        User user;
        try {
            authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password())
            );
            user = userRepository.findActiveByUsername(request.username())
                    .orElseThrow(() -> new AuthenticationException("User not found") {});
        } catch (AuthenticationException e) {
            loginAttemptService.recordFailure(request.username(), ipAddress);
            auditService.logLoginFailure(request.username(), ipAddress);
            throw e;
        }

        loginAttemptService.recordSuccess(request.username());

        if (user.isMfaEnabled()) {
            // Връщаме временен отговор — фронтендът ще изпрати TOTP кода
            auditService.logEvent("USER", user.getId().toString(),
                "LOGIN_MFA_REQUIRED", user, ipAddress, false, null);
            return LoginResponse.mfaRequired(user.getId());
        }

        return issueTokens(user, ipAddress);
    }

    @Transactional
    public LoginResponse loginWithMfa(MfaLoginRequest request, String ipAddress) {
        User user = userRepository.findById(request.userId())
                .filter(User::isActive)
                .orElseThrow(() -> new AuthenticationException("User not found") {});

        // TOTP верификацията се прави в MfaService — тук само издаваме токени
        return issueTokens(user, ipAddress);
    }

    @Transactional
    public TokenRefreshResponse refreshToken(String rawRefreshToken) {
        String tokenHash = hashToken(rawRefreshToken);
        RefreshToken stored = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid refresh token"));

        if (stored.isRevoked() || stored.isExpired()) {
            throw new IllegalArgumentException("Refresh token expired or revoked");
        }

        User user = stored.getUser();
        String newAccessToken = tokenProvider.generateAccessToken(user);
        return new TokenRefreshResponse(newAccessToken);
    }

    @Transactional
    public void logout(UUID userId) {
        refreshTokenRepository.revokeAllByUserId(userId);
        log.debug("All refresh tokens revoked for user {}", userId);
    }

    private LoginResponse issueTokens(User user, String ipAddress) {
        String accessToken = tokenProvider.generateAccessToken(user);
        String rawRefreshToken = UUID.randomUUID().toString();

        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .tokenHash(hashToken(rawRefreshToken))
                .expiresAt(Instant.now().plusMillis(refreshTokenExpirationMs))
                .build();
        refreshTokenRepository.save(refreshToken);

        userRepository.save(user);
        auditService.logLoginSuccess(user, ipAddress);

        return LoginResponse.success(accessToken, rawRefreshToken);
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
