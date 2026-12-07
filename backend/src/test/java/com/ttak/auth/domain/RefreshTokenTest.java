package com.ttak.auth.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.time.LocalDateTime;
import static org.assertj.core.api.Assertions.assertThat;

class RefreshTokenTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 10, 0);
    private static final Duration TTL = Duration.ofDays(14);

    @Test
    @DisplayName("[NFR-SEC-02] 발급 후 14일 - 1초에는 만료 전, 정확히 14일부터 만료")
    void expiryBoundary() {
        RefreshToken token = RefreshToken.issue(1L, "a".repeat(64), "family-1", NOW, TTL);

        assertThat(token.isExpired(NOW.plus(TTL).minusSeconds(1))).isFalse();
        assertThat(token.isExpired(NOW.plus(TTL))).isTrue();
    }

    @Test
    @DisplayName("[S-06] 새로 발급한 토큰은 교체되지도, 무효화되지도 않은 상태다")
    void newTokenIsActive() {
        RefreshToken token = RefreshToken.issue(1L, "a".repeat(64), "family-1", NOW, TTL);

        assertThat(token.isReplaced()).isFalse();
        assertThat(token.isRevoked()).isFalse();
        assertThat(token.isReplacedWithin(NOW, Duration.ofSeconds(10))).isFalse();   // 교체 안 됐으면 항상 false
    }
}