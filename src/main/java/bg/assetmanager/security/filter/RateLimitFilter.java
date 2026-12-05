package bg.assetmanager.security.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * МП — Rate Limiting Filter (token bucket per IP).
 *
 * Всеки IP получава CAPACITY токена. Токените се попълват с
 * REFILL_RATE на секунда. При изчерпване → HTTP 429.
 *
 * Реализацията е leaky-bucket приближение с ConcurrentHashMap —
 * без external библиотеки, подходящо за демо в тезата.
 */
@Slf4j
@Component
@Order(1)
public class RateLimitFilter implements Filter {

    private static final int CAPACITY    = 60;    // макс. заявки в прозорец
    private static final int REFILL_RATE = 60;    // токени на секунда (1/сек = 60/мин)
    private static final long WINDOW_MS  = 60_000; // 1 минута прозорец

    private record Bucket(AtomicInteger tokens, long windowStart) {}

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest  req = (HttpServletRequest)  request;
        HttpServletResponse res = (HttpServletResponse) response;

        String ip = extractIp(req);

        if (!allowRequest(ip)) {
            log.warn("Rate limit exceeded for IP: {}", ip);
            res.setStatus(HttpServletResponse.SC_BAD_REQUEST + 29);  // 429
            res.setContentType("application/json");
            res.getWriter().write("{\"error\":\"Too Many Requests\",\"retryAfterSeconds\":60}");
            return;
        }

        chain.doFilter(request, response);
    }

    private boolean allowRequest(String ip) {
        long now = Instant.now().toEpochMilli();

        Bucket bucket = buckets.compute(ip, (k, existing) -> {
            if (existing == null || now - existing.windowStart() >= WINDOW_MS) {
                return new Bucket(new AtomicInteger(CAPACITY), now);
            }
            return existing;
        });

        int remaining = bucket.tokens().decrementAndGet();
        return remaining >= 0;
    }

    // -------------------------------------------------------

    private String extractIp(HttpServletRequest req) {
        String forwarded = req.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return req.getRemoteAddr();
    }

    // Package-visible for tests
    int getRemainingTokens(String ip) {
        Bucket b = buckets.get(ip);
        return b == null ? CAPACITY : b.tokens().get();
    }

    void reset(String ip) {
        buckets.remove(ip);
    }
}
