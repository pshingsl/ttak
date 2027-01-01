package com.ttak.auth.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 관리자 Refresh Token 설정 검사. 빠뜨리거나 0이면 서버가 켜지지 않아야 한다 (조용히 "바로 만료"가 되지 않게) */
class AdminRefreshTokenPropertiesTest {

    @Test
    @DisplayName("[결정 C] 8시간은 받는다")
    void acceptsPositiveTtl() {
        assertThat(new AdminRefreshTokenProperties(Duration.ofHours(8)).ttl()).isEqualTo(Duration.ofHours(8));
    }

    @Test
    @DisplayName("[결정 C] 빠뜨림(null), 0, 음수는 거절한다")
    void rejectsMissingZeroOrNegative() {
        assertThatThrownBy(() -> new AdminRefreshTokenProperties(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AdminRefreshTokenProperties(Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AdminRefreshTokenProperties(Duration.ofHours(-1))).isInstanceOf(IllegalArgumentException.class);
    }
}