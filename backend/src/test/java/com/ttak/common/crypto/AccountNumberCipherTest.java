package com.ttak.common.crypto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Spring 없이 암호화 클래스만 확인한다. 키는 테스트용 가짜 값이다.
 * "test-only-account-key-v1-0000000", "...-v2-0000000"(각 32바이트)를 Base64로 바꾼 값.
 */
class AccountNumberCipherTest {

    static final String KEY_V1 = "dGVzdC1vbmx5LWFjY291bnQta2V5LXYxLTAwMDAwMDA=";
    static final String KEY_V2 = "dGVzdC1vbmx5LWFjY291bnQta2V5LXYyLTAwMDAwMDA=";
    private static final String ACCOUNT = "0000000000123";

    private final AccountNumberCipher v1Only = cipher(1, Map.of(1, KEY_V1));

    // ---- conventions.md 20장 "반드시 테스트하는 것" ----

    @Test
    @DisplayName("[20장-1] 같은 계좌번호를 두 번 암호화하면 결과가 다르다 (IV가 매번 바뀜)")
    void sameInputGivesDifferentOutput() {
        assertThat(v1Only.encrypt(ACCOUNT)).isNotEqualTo(v1Only.encrypt(ACCOUNT));
    }

    @Test
    @DisplayName("[20장-2] 암호문을 1바이트만 바꿔도 복호화가 실패한다 (태그 확인)")
    void tamperedCiphertextFails() {
        byte[] encrypted = v1Only.encrypt(ACCOUNT);
        encrypted[20] ^= 1;   // ^= 1: 그 바이트의 마지막 비트 하나만 뒤집는다 (암호문 부분)

        assertThatThrownBy(() -> v1Only.decrypt(encrypted))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining(ACCOUNT);
    }

    @Test
    @DisplayName("[20장-3] v1로 잠근 값은 v2를 추가하고 현재 버전을 2로 바꾼 뒤에도 풀린다")
    void oldVersionStillDecryptsAfterRotation() {
        byte[] lockedWithV1 = v1Only.encrypt(ACCOUNT);

        AccountNumberCipher rotated = cipher(2, Map.of(1, KEY_V1, 2, KEY_V2));

        assertThat(rotated.decrypt(lockedWithV1)).isEqualTo(ACCOUNT);
        assertThat(rotated.encrypt(ACCOUNT)[0]).isEqualTo((byte) 2);   // 새로 잠그는 값은 v2
    }

    @Test
    @DisplayName("[20장-4] 복호화한 값은 원래 계좌번호와 같다")
    void roundTrip() {
        assertThat(v1Only.decrypt(v1Only.encrypt(ACCOUNT))).isEqualTo(ACCOUNT);
    }

    // ---- 형식과 실패 처리 ----

    @Test
    @DisplayName("[20장] 저장 형식은 [버전 1][IV 12][암호문 + 태그 16]이다")
    void storedFormat() {
        byte[] encrypted = v1Only.encrypt(ACCOUNT);

        assertThat(encrypted[0]).isEqualTo((byte) 1);
        assertThat(encrypted).hasSize(1 + 12 + ACCOUNT.length() + 16);   // 42바이트
        // V3의 ck_seller_account_enc_length(30 이상)를 가장 짧은 계좌번호(10자리)도 통과한다
        assertThat(v1Only.encrypt("1234567890").length).isGreaterThanOrEqualTo(30);
    }

    @Test
    @DisplayName("[AAD] 맨 앞 키 버전 바이트를 바꾸면 (두 키가 다 있어도) 복호화가 실패한다")
    void tamperedVersionByteFails() {
        AccountNumberCipher both = cipher(1, Map.of(1, KEY_V1, 2, KEY_V2));
        byte[] encrypted = both.encrypt(ACCOUNT);
        encrypted[0] = 2;   // v1로 잠근 값을 v2라고 속임

        assertThatThrownBy(() -> both.decrypt(encrypted))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("[20장] 설정에 없는 키 버전의 암호문은 실패하고, 메시지에 버전을 알려준다")
    void unknownVersionFails() {
        byte[] lockedWithV2 = cipher(2, Map.of(2, KEY_V2)).encrypt(ACCOUNT);

        assertThatThrownBy(() -> v1Only.decrypt(lockedWithV2))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("v2");
    }

    @Test
    @DisplayName("[POL-37] 너무 짧은 값(암호화하지 않은 계좌번호 등)은 풀지 않고 실패한다")
    void tooShortInputFails() {
        assertThatThrownBy(() -> v1Only.decrypt(ACCOUNT.getBytes()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining(ACCOUNT);
    }

    private static AccountNumberCipher cipher(int activeVersion, Map<Integer, String> keys) {
        return new AccountNumberCipher(new AccountEncryptionProperties(activeVersion, keys));
    }
}