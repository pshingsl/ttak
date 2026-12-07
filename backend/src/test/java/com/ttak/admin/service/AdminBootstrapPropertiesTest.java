package com.ttak.admin.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminBootstrapPropertiesTest {

    @Test
    @DisplayName("[16장] 둘 다 비어 있으면 서버는 켜지고, 관리자는 만들지 않는다")
    void bothEmptyIsNotConfigured() {
        assertThat(new AdminBootstrapProperties("", "", null).isConfigured()).isFalse();
    }

    @Test
    @DisplayName("[16장] 아이디만 있고 비밀번호가 없으면 서버가 켜지지 않는다 (설정 실수)")
    void onlyLoginIdIsRejected() {
        assertThatThrownBy(() -> new AdminBootstrapProperties("admin01", "", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[16장] 비밀번호 11자는 막고 12자는 통과한다")
    void passwordLengthBoundary() {
        assertThatThrownBy(() -> new AdminBootstrapProperties("admin01", "a".repeat(11), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("a".repeat(11));   // 오류 메시지에 비밀번호가 없다

        assertThat(new AdminBootstrapProperties("admin01", "a".repeat(12), null).isConfigured()).isTrue();
    }

    @Test
    @DisplayName("[NFR-SEC-08] toString()에 아이디도 비밀번호도 없다")
    void toStringHidesSecrets() {
        AdminBootstrapProperties properties = new AdminBootstrapProperties("admin01", "secret-password-1", null);

        assertThat(properties.toString()).doesNotContain("admin01", "secret-password-1");
    }
}