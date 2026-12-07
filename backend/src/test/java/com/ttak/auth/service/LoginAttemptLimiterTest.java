package com.ttak.auth.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.security.AuthLimitProperties;
import com.ttak.common.time.TestClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 로그인 시도 제한 (S-02). 통합 테스트용 설정은 제한을 사실상 없애 두었으므로(application-test.yml),
 * 여기서 실제 규칙 값(5회, 15분)으로 객체를 직접 만들어 확인한다.
 */
class LoginAttemptLimiterTest {

    private static final String IP = "203.0.113.10";        // 문서·테스트용으로 정해진 IP 대역 (RFC 5737)
    private static final String OTHER_IP = "203.0.113.20";

    private final TestClock clock = TestClock.at("2026-12-08T10:00:00");
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(
            new AuthLimitProperties(5, Duration.ofMinutes(15), 20, 100_000), clock);

    @Test
    @DisplayName("[S-02] 4번 실패까지는 잠기지 않는다")
    void fourFailuresDoNotLock() {
        failTimes("testuser01", IP, 4);

        assertThatNoException().isThrownBy(() -> limiter.checkNotLocked("testuser01", IP));
    }

    @Test
    @DisplayName("[S-02] 5번 연속 실패하면 잠긴다")
    void fiveFailuresLock() {
        failTimes("testuser01", IP, 5);

        assertLocked("testuser01", IP);
    }

    @Test
    @DisplayName("[S-02] 마지막 실패 후 15분이 지나면 풀린다 (14분 59초에는 아직 잠김)")
    void lockExpiresAfter15Minutes() {
        failTimes("testuser01", IP, 5);

        clock.advance(Duration.ofMinutes(14).plusSeconds(59));
        assertLocked("testuser01", IP);

        clock.advance(Duration.ofSeconds(1));
        assertThatNoException().isThrownBy(() -> limiter.checkNotLocked("testuser01", IP));
    }

    @Test
    @DisplayName("[S-02] 성공하면 실패 기록이 지워져서, 다시 5번을 틀려야 잠긴다")
    void successResetsFailures() {
        failTimes("testuser01", IP, 4);
        limiter.recordSuccess("testuser01", IP);
        failTimes("testuser01", IP, 4);

        assertThatNoException().isThrownBy(() -> limiter.checkNotLocked("testuser01", IP));
    }

    @Test
    @DisplayName("[S-02] 같은 아이디라도 다른 IP는 잠기지 않는다 (데모 계정을 남이 잠글 수 없게)")
    void otherIpIsNotLocked() {
        failTimes("demobuyer", IP, 5);

        assertThatNoException().isThrownBy(() -> limiter.checkNotLocked("demobuyer", OTHER_IP));
    }

    @Test
    @DisplayName("[S-02] 아이디 대소문자를 바꿔도 같은 계정으로 센다 (DB가 대소문자를 구분하지 않으므로)")
    void loginIdIsCaseInsensitive() {
        failTimes("testuser01", IP, 3);
        failTimes("TestUser01", IP, 2);

        assertLocked("TESTUSER01", IP);
    }

    private void failTimes(String loginId, String ip, int times) {
        for (int i = 0; i < times; i++) {
            limiter.recordFailure(loginId, ip);
        }
    }

    private void assertLocked(String loginId, String ip) {
        assertThatThrownBy(() -> limiter.checkNotLocked(loginId, ip))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode())
                        .isEqualTo(ErrorCode.TOO_MANY_LOGIN_ATTEMPTS));
    }
}