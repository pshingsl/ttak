package com.ttak.common.crypto;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Base64;
import java.util.Map;

/**
 * 계좌번호 암호화 키 설정 (conventions.md 20장).
 * <p>
 * ttak:
 * account-encryption:
 * active-key-version: 1          ← 새로 암호화할 때 쓰는 키 버전
 * keys:
 * 1: ${ACCOUNT_ENCRYPTION_KEY_V1}   ← 버전별 키 (32바이트를 Base64로)
 * <p>
 * [키를 여러 개 두는 이유]
 * 키가 새어 나갔다고 의심되면 v2를 추가하고 active를 2로 바꾼다.
 * 새로 저장하는 값은 v2로, 기존 값은 v1으로 계속 풀린다. 서비스를 멈추지 않고 키를 바꿀 수 있다.
 * <p>
 * [서버가 켜질 때 검사하는 것] 하나라도 틀리면 서버가 켜지지 않는다 (JwtProperties와 같은 방식)
 * - 키가 하나 이상 있다
 * - 버전은 1~255 (암호문 맨 앞 1바이트에 들어가야 함)
 * - 현재 버전의 키가 있다
 * - 모든 키가 Base64이고, 풀면 정확히 32바이트 (AES-256)
 * <p>
 * 오류 메시지와 toString()에 키 값을 넣지 않는다 (서버 시작 로그에 찍힘).
 */
@ConfigurationProperties(prefix = "ttak.account-encryption")
public record AccountEncryptionProperties(int activeKeyVersion, Map<Integer, String> keys) {

    /**
     * AES-256은 256비트 = 32바이트 키를 쓴다. 16바이트(AES-128)도 동작하지만 정한 규칙은 256이다
     */
    static final int KEY_BYTES = 32;
    static final int MIN_VERSION = 1;
    static final int MAX_VERSION = 255;

    public AccountEncryptionProperties {
        if (keys == null || keys.isEmpty()) {
            throw new IllegalArgumentException("ttak.account-encryption.keys에 키가 하나 이상 있어야 합니다");
        }
        for (Map.Entry<Integer, String> entry : keys.entrySet()) {
            validateKey(entry.getKey(), entry.getValue());
        }
        if (!keys.containsKey(activeKeyVersion)) {
            throw new IllegalArgumentException(
                    "ttak.account-encryption.active-key-version(" + activeKeyVersion + ")의 키가 keys에 없습니다");
        }
        // 바깥에서 받은 Map을 그대로 두면, 누가 나중에 그 Map을 고칠 때 설정도 같이 바뀐다. 바꿀 수 없는 복사본으로 둔다
        keys = Map.copyOf(keys);
    }

    private static void validateKey(Integer version, String base64Key) {
        if (version == null || version < MIN_VERSION || version > MAX_VERSION) {
            throw new IllegalArgumentException("계좌 암호화 키 버전은 " + MIN_VERSION + "~" + MAX_VERSION + "이어야 합니다");
        }
        String envName = "ACCOUNT_ENCRYPTION_KEY_V" + version;

        // ① 환경변수를 아예 못 찾음: Spring이 ${...}를 풀지 못해 글자 그대로 들어온다 → .env를 못 읽는 상황
        if (base64Key != null && base64Key.startsWith("${")) {
            throw new IllegalArgumentException(envName + "를 찾지 못했습니다 (.env가 읽히지 않았거나 그 줄이 없음)");
        }
        // ② 찾았는데 비어 있음
        if (base64Key == null || base64Key.isBlank()) {
            throw new IllegalArgumentException(envName + "가 비어 있습니다");
        }

        // ③ 값은 있는데 형식이 틀림. 키 값은 절대 넣지 않고, 길이만 넣는다 (길이는 비밀이 아니고, 원인을 가르는 데 충분하다)
        String trimmed = base64Key.trim();
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(trimmed);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(envName + "가 Base64가 아닙니다 (받은 글자 수=" + trimmed.length() + ", 44여야 함)");
        }
        if (decoded.length != KEY_BYTES) {
            throw new IllegalArgumentException(envName + "를 풀면 " + decoded.length + "바이트입니다 (32여야 함, 받은 글자 수="
                    + trimmed.length() + ")");
        }
    }

    /**
     * 키 값은 넣지 않고, 어느 환경변수를 어떻게 채우는지만 알려준다
     */
    private static String keyGuide(int version) {
        return "계좌 암호화 키 v" + version + "(환경변수 ACCOUNT_ENCRYPTION_KEY_V" + version
                + ")는 32바이트를 Base64로 바꾼 값이어야 합니다";
    }

    @Override
    public String toString() {
        return "AccountEncryptionProperties[activeKeyVersion=" + activeKeyVersion
                + ", keyVersions=" + keys.keySet() + "]";
    }
}
