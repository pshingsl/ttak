package com.ttak.auth.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 관리자 Refresh Token 도메인 규칙 (F-0 결정 C). 시각은 고정 값으로 넣는다 */
class AdminRefreshTokenTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 10, 0);
    private static final LocalDateTime END = NOW.plusHours(8);

    @Test
    @DisplayName("[결정 C] 만료 시각 1초 전에는 만료 전, 정확히 그 시각부터 만료")
    void expiryBoundary() {
        AdminRefreshToken token = AdminRefreshToken.issue(1L, "a".repeat(64), "family-1", NOW, END);

        assertThat(token.isExpired(END.minusSeconds(1))).isFalse();
        assertThat(token.isExpired(END)).isTrue();
    }

    @Test
    @DisplayName("[결정 C] 남은 시간은 쿠키 Max-Age가 된다. 지나면 0 (음수가 되지 않음)")
    void remaining() {
        AdminRefreshToken token = AdminRefreshToken.issue(1L, "a".repeat(64), "family-1", NOW, END);

        assertThat(token.remaining(NOW)).isEqualTo(Duration.ofHours(8));
        assertThat(token.remaining(NOW.plusHours(3))).isEqualTo(Duration.ofHours(5));
        assertThat(token.remaining(END.plusMinutes(1))).isEqualTo(Duration.ZERO);
    }

    @Test
    @DisplayName("[결정 C] 만료 시각이 지금보다 뒤가 아니면 만들지 않는다 (이미 끝난 토큰을 발급하지 않음)")
    void rejectsExpiryNotAfterNow() {
        assertThatThrownBy(() -> AdminRefreshToken.issue(1L, "a".repeat(64), "family-1", NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AdminRefreshToken.issue(1L, "a".repeat(64), "family-1", NOW, NOW.minusSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}