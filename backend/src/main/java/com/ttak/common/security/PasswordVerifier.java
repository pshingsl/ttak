package com.ttak.common.security;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * 로그인할 때 비밀번호를 비교한다. 회원 로그인(AuthService)과 관리자 로그인(AdminAuthService)이 같이 쓴다.
 *
 * [왜 따로 꺼냈나]
 * "없는 아이디도 가짜 해시로 비교"(시간 차이 공격 방지)와 "72바이트 초과는 비교 안 함"은
 * 두 로그인이 똑같이 지켜야 하는 보안 규칙이다. 복사해 두면 한쪽만 고쳐서 다른 쪽에 구멍이 생기기 쉽다.
 *
 * [가짜 해시] 서버가 켜질 때 무작위 값으로 한 번 만든다. 어떤 비밀번호를 넣어도 맞지 않는다.
 * 같은 PasswordEncoder로 만들어서, 실제 회원 해시와 비교 시간이 같다.
 * 주의: PasswordConfig에서 BCrypt의 느린 정도(10)를 바꾸면, 기존 해시는 예전 값이라 시간이 달라진다 (PasswordConfig 주석).
 */
@Component
public class PasswordVerifier {

    /** BCrypt는 비밀번호의 앞 72바이트만 쓴다 (PasswordConfig 주석). */
    private static final int BCRYPT_MAX_BYTES = 72;

    private final PasswordEncoder passwordEncoder;
    private final String dummyHash;

    public PasswordVerifier(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
        this.dummyHash = passwordEncoder.encode("dummy-" + UUID.randomUUID());
    }

    /**
     * 비밀번호가 맞는지.
     *
     * @param rawPassword 사용자가 입력한 비밀번호
     * @param storedHash  DB의 해시. 아이디가 없으면 null을 넘긴다. 그래도 가짜 해시로 똑같이 비교해서 시간을 맞춘다
     * @return 맞으면 true. storedHash가 null이면 비교는 하되 항상 false
     */
    public boolean matches(String rawPassword, String storedHash) {
        // 72바이트를 넘으면 BCrypt가 비교하지 못하거나(버전에 따라 예외) 뒤를 무시한다.
        // 가입 규칙상 그런 비밀번호는 없으니 바로 false. 계정 유무와 상관없는 판단이라 시간으로 드러나는 정보도 없다.
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            return false;
        }
        boolean hashExists = storedHash != null;
        boolean matched = passwordEncoder.matches(rawPassword, hashExists ? storedHash : dummyHash);
        // 가짜 해시와는 절대 맞지 않지만, 혹시라도 맞는 경우를 대비해 "진짜 해시가 있을 때만" true로 한다
        return hashExists && matched;
    }
}