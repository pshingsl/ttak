package com.ttak.common.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

@ConfigurationProperties(prefix = "ttak.jwt")
public record JwtProperties(String secret, Duration accessTokenTtl) {

    /**
     * 비밀키 최소 길이. HS256 서명은 256비트(= 32바이트) 이상의 키를 요구한다 (RFC 7518 3.2).
     * 짧은 키는 컴퓨터로 하나씩 대입해 보는 공격에 금방 풀리고, 풀리면 누구든 관리자 토큰을 만들 수 있다.
     */
    private static final int MIN_SECRET_BYTES = 32;

    /**
     * record의 "간결한 생성자(compact constructor)".
     * 괄호 없이 쓰면, 필드에 값이 들어가기 직전에 이 안의 코드가 먼저 실행된다. 검사하기 좋은 자리다.
     */
    public JwtProperties {
        // 글자 수가 아니라 바이트 수로 센다. 한글 한 글자는 UTF-8에서 3바이트라서 둘이 다를 수 있다.
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            // 주의: 오류 메시지에 secret 값을 절대 넣지 않는다. 이 메시지는 서버 시작 로그에 그대로 찍힌다.
            throw new IllegalArgumentException("ttak.jwt.secret(환경변수 JWT_SECRET)은 " + MIN_SECRET_BYTES + "바이트 이상이어야 합니다");
        }

        if (accessTokenTtl == null || accessTokenTtl.isZero() || accessTokenTtl.isNegative()) {
            throw new IllegalArgumentException("ttak.jwt.access-token-ttl은 0보다 커야 합니다");
        }
    }
}
