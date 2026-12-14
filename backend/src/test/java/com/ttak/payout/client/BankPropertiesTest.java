package com.ttak.payout.client;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 모의 은행 설정 검사: 잘못 넣으면 서버가 켜지지 않는다 */
class BankPropertiesTest {

    private static final Duration C3 = Duration.ofSeconds(3);
    private static final Duration R10 = Duration.ofSeconds(10);

    @Test
    @DisplayName("[conventions 16장] 주소가 없거나(환경변수 MOCK_BANK_URL 빠짐) http가 아니면 켜지지 않는다")
    void baseUrl() {
        assertThatThrownBy(() -> new BankProperties(null, C3, R10, Duration.ofMinutes(5)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BankProperties("${MOCK_BANK_URL}", C3, R10, Duration.ofMinutes(5)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[12-0 약점 ①] stale-request-after가 연결+응답 제한(13초) 이하면 켜지지 않는다 (아직 기다리는 시도를 조회하면 실패로 오판)")
    void staleRequestAfterMustExceedTimeouts() {
        assertThatThrownBy(() -> new BankProperties("http://x", C3, R10, Duration.ofSeconds(13)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatNoException().isThrownBy(() -> new BankProperties("http://x", C3, R10, Duration.ofSeconds(14)));
    }

    @Test
    @DisplayName("제한 시간이 0 이하면 켜지지 않는다")
    void positiveDurations() {
        assertThatThrownBy(() -> new BankProperties("http://x", Duration.ZERO, R10, Duration.ofMinutes(5)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BankProperties("http://x", C3, null, Duration.ofMinutes(5)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}