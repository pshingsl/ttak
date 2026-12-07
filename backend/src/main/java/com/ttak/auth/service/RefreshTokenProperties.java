package com.ttak.auth.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Refresh Token 설정 (NFR-SEC-02, S-06).
 *
 *   ttak:
 *     refresh-token:
 *       ttl: 14d             유효 기간
 *       reuse-grace: 10s     교체된 토큰이 다시 와도 도난으로 보지 않는 시간 (여러 탭이 동시에 재발급하는 경우)
 *       cookie-secure: true  쿠키에 Secure를 붙일지. 로컬(http)에서만 false
 *
 * JwtProperties(ttak.jwt)에 넣지 않은 이유: Refresh Token은 JWT가 아니라 DB에 저장하는 무작위 값이다.
 *
 * cookieSecure를 boolean이 아니라 Boolean으로 받는 이유:
 * boolean은 설정을 빠뜨리면 조용히 false가 된다. 배포 서버에서 빠뜨리면 Secure 없는 쿠키가 나간다.
 * Boolean은 빠뜨리면 null이 되어, 아래 검사에서 서버가 켜지지 않는다 (TtakPolicyProperties의 Integer와 같은 이유).
 */
@ConfigurationProperties(prefix = "ttak.refresh-token")
public record RefreshTokenProperties(Duration ttl, Duration reuseGrace, Boolean cookieSecure) {


    public RefreshTokenProperties {
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("ttak.refresh-token.ttl은 0보다 커야 합니다");
        }
        // 0은 허용한다 (재사용 유예 없음 = 교체된 토큰이 오면 바로 도난으로 봄). 음수만 막는다.
        if (reuseGrace == null || reuseGrace.isNegative()) {
            throw new IllegalArgumentException("ttak.refresh-token.reuse-grace는 0 이상이어야 합니다");
        }
        if (cookieSecure == null) {
            throw new IllegalArgumentException("ttak.refresh-token.cookie-secure를 정해야 합니다");
        }
    }
}
