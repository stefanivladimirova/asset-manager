package bg.assetmanager.service.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;

class LoginAttemptServiceTest {

    private LoginAttemptService service;

    @BeforeEach
    void setUp() {
        service = new LoginAttemptService();
    }

    @Test
    void noAttempts_notBlocked() {
        assertThatNoException().isThrownBy(
            () -> service.checkBlocked("user", "1.2.3.4"));
    }

    @Test
    void belowThreshold_notBlocked() {
        for (int i = 0; i < 4; i++) {
            service.recordFailure("user", "1.2.3.4");
        }
        assertThatNoException().isThrownBy(
            () -> service.checkBlocked("user", "1.2.3.4"));
    }

    @Test
    void atThreshold_blocked() {
        for (int i = 0; i < 5; i++) {
            service.recordFailure("user", "1.2.3.4");
        }
        assertThatThrownBy(() -> service.checkBlocked("user", "5.5.5.5"))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
    }

    @Test
    void ipBlockedIndependently() {
        for (int i = 0; i < 5; i++) {
            service.recordFailure("other-user", "1.2.3.4");
        }
        // "user" itself hasn't failed, but IP 1.2.3.4 is blocked
        assertThatThrownBy(() -> service.checkBlocked("clean-user", "1.2.3.4"))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
    }

    @Test
    void successResetsUsernameCounter() {
        for (int i = 0; i < 4; i++) {
            service.recordFailure("user", "9.9.9.9");
        }
        service.recordSuccess("user");

        // username cleared — different IP so IP counter also clean
        assertThatNoException().isThrownBy(
            () -> service.checkBlocked("user", "8.8.8.8"));
        assertThat(service.getAttemptCount("user")).isZero();
    }

    @Test
    void isBlocked_returnsTrueAfterLockout() {
        for (int i = 0; i < 5; i++) {
            service.recordFailure("user", "1.2.3.4");
        }
        assertThat(service.isBlocked("user")).isTrue();
        assertThat(service.isBlocked("1.2.3.4")).isTrue();
    }

    @Test
    void getAttemptCount_tracksAccurately() {
        service.recordFailure("user", "1.2.3.4");
        service.recordFailure("user", "1.2.3.4");
        assertThat(service.getAttemptCount("user")).isEqualTo(2);
    }
}
