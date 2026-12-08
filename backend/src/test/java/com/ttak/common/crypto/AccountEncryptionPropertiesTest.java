package com.ttak.common.crypto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.ttak.common.crypto.AccountNumberCipherTest.KEY_V1;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountEncryptionPropertiesTest {

    @Test
    @DisplayName("[20장] 환경변수가 비어 있으면(자리표시자 글자 그대로) 서버가 켜지지 않는다")
    void unresolvedPlaceholderIsRejected() {
        assertThatThrownBy(() -> new AccountEncryptionProperties(1, Map.of(1, "${ACCOUNT_ENCRYPTION_KEY_V1}")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ACCOUNT_ENCRYPTION_KEY_V1");
    }

    @Test
    @DisplayName("[20장] 32바이트가 아닌 키(AES-128 등)는 거부한다")
    void wrongKeyLengthIsRejected() {
        String key16Bytes = "dGVzdC1rZXktMTYtYnl0ZQ==";   // "test-key-16-byte"

        assertThatThrownBy(() -> new AccountEncryptionProperties(1, Map.of(1, key16Bytes)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining(key16Bytes);   // 오류 메시지에 키 값이 없다
    }

    @Test
    @DisplayName("[20장] 현재 버전의 키가 없으면 서버가 켜지지 않는다")
    void activeVersionMustHaveKey() {
        assertThatThrownBy(() -> new AccountEncryptionProperties(2, Map.of(1, KEY_V1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("active-key-version");
    }

    @Test
    @DisplayName("[20장] 키 버전은 1~255만 (암호문 첫 1바이트에 들어가야 함)")
    void versionMustFitOneByte() {
        assertThatThrownBy(() -> new AccountEncryptionProperties(256, Map.of(256, KEY_V1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AccountEncryptionProperties(0, Map.of(0, KEY_V1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[NFR-SEC-08] toString()에 키 값이 없다")
    void toStringHidesKeys() {
        assertThat(new AccountEncryptionProperties(1, Map.of(1, KEY_V1)).toString())
                .doesNotContain(KEY_V1)
                .contains("activeKeyVersion=1");
    }
}