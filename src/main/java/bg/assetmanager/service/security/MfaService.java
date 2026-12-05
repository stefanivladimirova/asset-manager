package bg.assetmanager.service.security;

import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.user.UserRepository;
import bg.assetmanager.web.dto.auth.MfaSetupResponse;
import dev.samstevens.totp.code.*;
import dev.samstevens.totp.exceptions.QrGenerationException;
import dev.samstevens.totp.qr.QrData;
import dev.samstevens.totp.qr.QrGenerator;
import dev.samstevens.totp.qr.ZxingPngQrGenerator;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import dev.samstevens.totp.secret.SecretGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Base64;
import java.util.UUID;

import static dev.samstevens.totp.util.Utils.getDataUriForImage;

@Slf4j
@Service
@RequiredArgsConstructor
public class MfaService {

    private final UserRepository userRepository;

    @Value("${app.mfa.issuer}")
    private String issuer;

    private final SecretGenerator secretGenerator = new DefaultSecretGenerator();

    @Transactional
    public MfaSetupResponse generateSetup(User user) {
        String secret = secretGenerator.generate();

        QrData qrData = new QrData.Builder()
                .label(user.getEmail())
                .secret(secret)
                .issuer(issuer)
                .algorithm(HashingAlgorithm.SHA1)
                .digits(6)
                .period(30)
                .build();

        QrGenerator qrGenerator = new ZxingPngQrGenerator();
        String qrCodeUri;
        try {
            qrCodeUri = getDataUriForImage(qrGenerator.generate(qrData), qrGenerator.getImageMimeType());
        } catch (QrGenerationException e) {
            throw new RuntimeException("QR code generation failed", e);
        }

        // Reload to avoid detached-entity issues, then save the pending secret
        User fresh = userRepository.findById(user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        fresh.setTotpSecret(secret);
        userRepository.save(fresh);

        return new MfaSetupResponse(secret, qrCodeUri, secret);
    }

    @Transactional
    public void enableMfa(User user, String totpCode) {
        // Reload from DB — the @AuthenticationPrincipal object is stale
        // relative to the secret saved during generateSetup
        User fresh = userRepository.findById(user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (fresh.getTotpSecret() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "MFA setup not initiated");
        }
        verifyCode(fresh.getTotpSecret(), totpCode);
        fresh.setMfaEnabled(true);
        userRepository.save(fresh);
    }

    public void verifyTotpOrThrow(UUID userId, String code) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid session"));
        if (!user.isMfaEnabled() || user.getTotpSecret() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "MFA not enabled");
        }
        verifyCode(user.getTotpSecret(), code);
    }

    @Transactional
    public void disableMfa(User user, String totpCode) {
        if (!user.isMfaEnabled() || user.getTotpSecret() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "MFA is not enabled");
        }
        verifyCode(user.getTotpSecret(), totpCode);
        user.setMfaEnabled(false);
        user.setTotpSecret(null);
        userRepository.save(user);
    }

    public boolean verifyCode(String secret, String code) {
        CodeVerifier verifier = new DefaultCodeVerifier(
                new DefaultCodeGenerator(),
                new SystemTimeProvider()
        );
        boolean valid = verifier.isValidCode(secret, code);
        if (!valid) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid MFA code");
        }
        return true;
    }
}
