package com.ttak.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * BCrypt가 우리가 기대하는 대로 동작하는지 확인한다.
 * 라이브러리를 시험한다기보다, "BCrypt가 어떻게 동작하는지"를 테스트로 적어 두는 공부용 성격이 크다.
 */
class PasswordEncoderTest {

    private final PasswordEncoder passwordEncoder = new PasswordConfig().passwordEncoder();

    @Test
    @DisplayName("[NFR-SEC-04] 해시에는 비밀번호 원문이 들어 있지 않고, BCrypt 형식(60자)이다")
    void hashDoesNotContainRawPassword() {
        String hash = passwordEncoder.encode("Test1234!");

        assertThat(hash)
                .doesNotContain("Test1234!")
                .startsWith("$2a$10$")
                .hasSize(60);
    }

    @Test
    @DisplayName("[NFR-SEC-04] 같은 비밀번호도 해시할 때마다 결과가 다르다 (소금 때문)")
    void sameRawPasswordGivesDifferentHashes() {
        String first = passwordEncoder.encode("Test1234!");
        String second = passwordEncoder.encode("Test1234!");

        // 결과는 다르지만, 둘 다 원래 비밀번호와 맞는다고 판단해야 한다
        assertThat(first).isNotEqualTo(second);
        assertThat(passwordEncoder.matches("Test1234!", first)).isTrue();
        assertThat(passwordEncoder.matches("Test1234!", second)).isTrue();
    }

    @Test
    @DisplayName("[NFR-SEC-04] 틀린 비밀번호는 맞지 않는다고 판단한다")
    void wrongPasswordDoesNotMatch() {
        String hash = passwordEncoder.encode("Test1234!");

        assertThat(passwordEncoder.matches("Test1234?", hash)).isFalse();
    }

    @Test
    @DisplayName("[API 4.1-1] 가입 규칙의 최대 길이(64자) 비밀번호도 해시하고 맞출 수 있다 (BCrypt 72바이트 제한 안쪽)")
    void maxLengthPasswordWorks() {
        String longPassword = "Aa1!" + "a".repeat(60);   // 64자

        String hash = passwordEncoder.encode(longPassword);

        assertThat(passwordEncoder.matches(longPassword, hash)).isTrue();
    }
}