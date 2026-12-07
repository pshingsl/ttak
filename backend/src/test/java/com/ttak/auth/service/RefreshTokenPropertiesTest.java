package com.ttak.auth.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * ttak.refresh-token 설정 검사. 잘못된 설정이면 서버가 켜지지 않아야 한다.
 * (조용히 켜지면 "14일"이 아니라 "0초" 토큰이 나가거나, Secure 여부가 정해지지 않은 쿠키가 나간다)
 */
class RefreshTokenPropertiesTest {

    private static final Duration TTL = Duration.ofDays(14);
    private static final Duration GRACE = Duration.ofSeconds(10);

    @Test
    @DisplayName("[NFR-SEC-02] 정상 설정은 통과한다")
    void validSettings() {
        assertThatNoException().isThrownBy(() -> new RefreshTokenProperties(TTL, GRACE, true));
    }

    @Test
    @DisplayName("[NFR-SEC-02] 유효 기간이 없거나 0이면 서버가 켜지지 않는다")
    void ttlMustBePositive() {
        assertThatThrownBy(() -> new RefreshTokenProperties(null, GRACE, true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RefreshTokenProperties(Duration.ZERO, GRACE, true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[S-06] 재사용 유예 시간은 0이면 되고(바로 도난 판정), 음수면 안 된다")
    void reuseGraceCanBeZeroButNotNegative() {
        assertThatNoException().isThrownBy(() -> new RefreshTokenProperties(TTL, Duration.ZERO, true));
        assertThatThrownBy(() -> new RefreshTokenProperties(TTL, Duration.ofSeconds(-1), true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[NFR-SEC-02] cookie-secure를 빠뜨리면 서버가 켜지지 않는다 (기본값으로 조용히 넘어가지 않게)")
    void cookieSecureIsRequired() {
        assertThatThrownBy(() -> new RefreshTokenProperties(TTL, GRACE, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cookie-secure");
    }
}