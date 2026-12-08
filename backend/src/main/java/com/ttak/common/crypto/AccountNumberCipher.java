package com.ttak.common.crypto;

import org.springframework.stereotype.Component;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 계좌번호 암호화·복호화 (POL-37, NFR-SEC-05, conventions.md 20장).
 * 이 프로젝트에서 javax.crypto.Cipher를 쓰는 유일한 클래스다. 다른 곳에서 Cipher를 직접 쓰지 않는다.
 *
 * [AES-256-GCM 기초]
 * - AES: 같은 키로 잠그고 푸는 암호. 키 32바이트 = AES-256
 * - GCM: 암호화하면서 "태그"(16바이트)도 같이 만든다. 암호문이 1비트라도 바뀌면 풀 때 태그가 맞지 않아 실패한다.
 *        → 몰래 고친 암호문을 그대로 풀어서 엉뚱한 계좌로 돈을 보내는 일을 막는다
 * - IV(12바이트): 암호화할 때마다 새로 뽑는 무작위 값. 같은 계좌번호도 매번 다른 암호문이 된다.
 *        같은 키로 같은 IV를 두 번 쓰면 GCM의 보호가 깨진다. 그래서 고정값·재사용을 금지한다 (20장)
 *
 * [저장 형식] [키 버전 1바이트][IV 12바이트][암호문 + 태그 16바이트]
 *   예: 13자리 계좌번호 → 1 + 12 + 13 + 16 = 42바이트
 *
 * [AAD: 키 버전 바이트도 보호한다]
 * 키 버전은 어떤 키로 풀지 알아야 해서 암호화하지 않고 맨 앞에 둔다.
 * 대신 "추가 인증 데이터"(AAD)로 태그 계산에 넣는다. 누가 1을 2로 바꾸면 태그가 맞지 않아 실패한다.
 *
 * [스레드]
 * Cipher 객체는 여러 요청이 같이 쓰면 안 된다. 그래서 호출할 때마다 Cipher.getInstance로 새로 만든다.
 * SecureRandom은 여러 스레드가 같이 써도 안전해서 하나를 계속 쓴다.
 */
@Component
public class AccountNumberCipher {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int VERSION_BYTES = 1;
    private static final int IV_BYTES = 12;          // GCM 권장 길이 (NIST SP 800-38D)
    private static final int TAG_BITS = 128;         // 16바이트. GCM에서 쓸 수 있는 가장 긴 태그
    private static final int TAG_BYTES = TAG_BITS / 8;
    private static final int HEADER_BYTES = VERSION_BYTES + IV_BYTES;

    /** 원문이 최소 1바이트라서, 정상 암호문은 이보다 짧을 수 없다 (V3의 ck_seller_account_enc_length와 같은 30) */
    static final int MIN_ENCRYPTED_BYTES = HEADER_BYTES + 1 + TAG_BYTES;

    private final Map<Integer, SecretKey> keys;
    private final int activeKeyVersion;
    private final SecureRandom secureRandom = new SecureRandom();

    public AccountNumberCipher(AccountEncryptionProperties properties) {
        Map<Integer, SecretKey> decodedKeys = new HashMap<>();
        properties.keys().forEach((version, base64Key) ->
                decodedKeys.put(version, new SecretKeySpec(Base64.getDecoder().decode(base64Key.trim()), "AES")));
        this.keys = Map.copyOf(decodedKeys);
        this.activeKeyVersion = properties.activeKeyVersion();
    }

    /**
     * 계좌번호를 현재 버전의 키로 암호화한다.
     *
     * @param accountNumber 숫자만 있는 계좌번호. 형식 검사는 AccountNumber가 먼저 한다
     * @return [버전][IV][암호문 + 태그]. seller_account.account_number_enc에 그대로 저장한다
     */
    public byte[] encrypt(String accountNumber) {
        Objects.requireNonNull(accountNumber, "accountNumber");

        byte[] iv = new byte[IV_BYTES];
        secureRandom.nextBytes(iv);                         // 매번 새 IV
        byte versionByte = (byte) activeKeyVersion;         // 1~255 → 1바이트 (200 같은 값은 음수로 보이지만 비트는 같다)

        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, keys.get(activeKeyVersion), new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(new byte[]{versionByte});      // 버전 바이트도 태그로 보호
            byte[] encryptedWithTag = cipher.doFinal(accountNumber.getBytes(StandardCharsets.UTF_8));

            // ByteBuffer: 바이트 배열을 차례로 이어 붙이는 도구
            return ByteBuffer.allocate(HEADER_BYTES + encryptedWithTag.length)
                    .put(versionByte)
                    .put(iv)
                    .put(encryptedWithTag)
                    .array();
        } catch (GeneralSecurityException e) {
            // JDK에 AES/GCM이 없거나 키가 잘못된 경우. 설정 검사를 통과했다면 생기지 않는다
            throw new IllegalStateException("계좌번호 암호화에 실패했습니다", e);
        }
    }

    /**
     * 암호문을 계좌번호로 푼다. 지급 요청을 보낼 때만 쓴다 (POL-37: 화면에는 가린 값만).
     *
     * @throws IllegalStateException 키 버전이 설정에 없거나, 암호문이 바뀌었거나, 키가 다를 때.
     *                               메시지에 계좌번호(원문·암호문)를 넣지 않는다. 키 버전만 넣는다
     */
    public String decrypt(byte[] encrypted) {
        if (encrypted == null || encrypted.length < MIN_ENCRYPTED_BYTES) {
            throw new IllegalStateException("계좌번호 암호문의 길이가 올바르지 않습니다");
        }

        // & 0xFF: Java의 byte는 -128~127이라, 200 같은 값이 음수로 읽힌다. 0~255로 되돌린다
        int version = encrypted[0] & 0xFF;
        SecretKey key = keys.get(version);
        if (key == null) {
            // 키를 설정에서 지웠는데 그 키로 잠근 값이 남아 있는 경우. 키를 지우면 안 되는 이유다
            throw new IllegalStateException("계좌 암호화 키 v" + version + "이 설정에 없습니다");
        }

        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            // IV는 1번째 바이트부터 12바이트
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, encrypted, VERSION_BYTES, IV_BYTES));
            cipher.updateAAD(encrypted, 0, VERSION_BYTES);
            // 13번째 바이트부터 끝까지가 암호문 + 태그. doFinal이 태그를 확인하고, 맞지 않으면 AEADBadTagException
            byte[] plain = cipher.doFinal(encrypted, HEADER_BYTES, encrypted.length - HEADER_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (AEADBadTagException e) {
            // 암호문이 바뀌었거나, 같은 버전 번호인데 키 값이 바뀐 경우 (.env의 키를 잘못 고침)
            throw new IllegalStateException("계좌번호 복호화에 실패했습니다: 암호문이 바뀌었거나 키가 다릅니다 (keyVersion=" + version + ")", e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("계좌번호 복호화에 실패했습니다 (keyVersion=" + version + ")", e);
        }
    }

    /** 지금 새로 암호화할 때 쓰는 키 버전. 테스트와 키 교체 확인용 */
    public int activeKeyVersion() {
        return activeKeyVersion;
    }
}