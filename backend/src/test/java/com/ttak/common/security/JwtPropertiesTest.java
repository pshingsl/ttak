package com.ttak.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtPropertiesTest {

    private static final Duration THIRTY_MINUTES = Duration.ofMinutes(30);

    @Test
    @DisplayName("[NFR-SEC-02] 비밀키가 32바이트면 통과한다 (경계 안쪽)")
    void secretOf32BytesIsAccepted() {
        assertThatNoException().isThrownBy(() -> new JwtProperties("a".repeat(32), THIRTY_MINUTES));
    }

    @Test
    @DisplayName("[NFR-SEC-02] 비밀키가 31바이트면 서버가 켜지지 않는다 (경계 바깥)")
    void secretOf31BytesIsRejected() {
        assertThatThrownBy(() -> new JwtProperties("a".repeat(31), THIRTY_MINUTES))
                .isInstanceOf(IllegalArgumentException.class)
                // 오류 메시지에 비밀키 값이 들어가지 않았는지도 확인한다 (로그에 찍히는 메시지라서)
                .hasMessageNotContaining("a".repeat(31));
    }

    @Test
    @DisplayName("[16장] .env에 JWT_SECRET이 없어서 '${JWT_SECRET}' 글자가 그대로 들어오면 서버가 켜지지 않는다")
    void unresolvedPlaceholderIsRejected() {
        assertThatThrownBy(() -> new JwtProperties("${JWT_SECRET}", THIRTY_MINUTES))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[NFR-SEC-02] 비밀키가 없으면 서버가 켜지지 않는다")
    void nullSecretIsRejected() {
        assertThatThrownBy(() -> new JwtProperties(null, THIRTY_MINUTES))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[NFR-SEC-02] 토큰 유효 시간이 0이면 서버가 켜지지 않는다")
    void zeroTtlIsRejected() {
        assertThatThrownBy(() -> new JwtProperties("a".repeat(32), Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }
}