package com.ttak.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

class PasswordVerifierTest {

    /** 진짜 BCrypt를 쓰되, 어떤 해시로 비교했는지 확인하려고 spy로 감싼다 (spy: 진짜 동작 + 호출 기록) */
    private final PasswordEncoder encoder = spy(new PasswordConfig().passwordEncoder());
    private final PasswordVerifier verifier = new PasswordVerifier(encoder);

    @Test
    @DisplayName("[NFR-SEC-04] 맞는 비밀번호는 true, 틀린 비밀번호는 false")
    void matchesRealHash() {
        String hash = encoder.encode("Test1234!");

        assertThat(verifier.matches("Test1234!", hash)).isTrue();
        assertThat(verifier.matches("Wrong1234!", hash)).isFalse();
    }

    @Test
    @DisplayName("[API 4.1] 해시가 없으면(없는 아이디) false지만, 가짜 해시로 BCrypt 비교는 한다 (시간 맞추기)")
    void nullHashStillRunsBcrypt() {
        assertThat(verifier.matches("Test1234!", null)).isFalse();

        // 가짜 해시(null이 아닌 어떤 값)로 matches가 실제로 불렸는지
        verify(encoder).matches(eq("Test1234!"), anyString());
    }

    @Test
    @DisplayName("[API 4.1] 72바이트를 넘는 비밀번호는 비교하지 않고 false")
    void over72BytesIsFalseWithoutComparing() {
        String hash = encoder.encode("Test1234!");

        assertThat(verifier.matches("가".repeat(25), hash)).isFalse();   // 75바이트

        verify(encoder, never()).matches(eq("가".repeat(25)), anyString());
    }
}