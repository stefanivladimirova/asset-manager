package bg.assetmanager.service.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * МП — Защита срещу brute-force атаки на login endpoint.
 *
 * Алгоритъм:
 *   - Следи неуспешни опити по (username + IP) и само по IP
 *   - След MAX_ATTEMPTS неуспешни опита → блокиране за LOCKOUT_DURATION секунди
 *   - Успешен login нулира броячите за username
 *
 * Съхранението е in-memory (ConcurrentHashMap) — подходящо за демо/теза.
 * В продукция: Redis с TTL.
 */
@Slf4j
@Service
public class LoginAttemptService {

    private static final int MAX_ATTEMPTS = 5;
    private static final long LOCKOUT_SECONDS = 300;   // 5 минути

    private record AttemptRecord(int count, Instant lockedUntil) {
        boolean isLocked() {
            return lockedUntil != null && Instant.now().isBefore(lockedUntil);
        }
    }

    private final ConcurrentHashMap<String, AttemptRecord> attempts = new ConcurrentHashMap<>();

    /**
     * Проверява дали username или IP са заключени. Хвърля 429 ако са.
     */
    public void checkBlocked(String username, String ip) {
        checkKey(username);
        checkKey(ip);
    }

    /**
     * Регистрира неуспешен опит за username и IP.
     */
    public void recordFailure(String username, String ip) {
        increment(username);
        increment(ip);
    }

    /**
     * Нулира броячите след успешен login.
     */
    public void recordSuccess(String username) {
        attempts.remove(username);
    }

    public boolean isBlocked(String key) {
        AttemptRecord rec = attempts.get(key);
        return rec != null && rec.isLocked();
    }

    public int getAttemptCount(String key) {
        AttemptRecord rec = attempts.get(key);
        return rec == null ? 0 : rec.count();
    }

    // -------------------------------------------------------

    private void checkKey(String key) {
        AttemptRecord rec = attempts.get(key);
        if (rec != null && rec.isLocked()) {
            log.warn("Brute-force block triggered for key: {}", key);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Too many failed login attempts. Try again in " + LOCKOUT_SECONDS + " seconds.");
        }
    }

    private void increment(String key) {
        attempts.compute(key, (k, existing) -> {
            int newCount = (existing == null ? 0 : existing.count()) + 1;
            Instant lockUntil = newCount >= MAX_ATTEMPTS
                ? Instant.now().plusSeconds(LOCKOUT_SECONDS)
                : null;
            if (lockUntil != null) {
                log.warn("Brute-force lockout applied for key: {} after {} attempts", key, newCount);
            }
            return new AttemptRecord(newCount, lockUntil);
        });
    }
}
