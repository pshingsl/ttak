package com.ttak.auth.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 관리자 Refresh Token 설정 (NFR-SEC-02, F-0 결정 C, 2027-01-01 결정).
 *
 *   ttak:
 *     admin-refresh-token:
 *       ttl: 8h     로그인부터 이 시간이 지나면 다시 로그인. 재발급해도 늘어나지 않는다
 *
 * 재사용 유예(reuse-grace)와 쿠키 Secure는 회원과 같은 값을 쓴다 (RefreshTokenProperties).
 * 관리자만 다르게 둘 이유가 없고, 두 곳에 두면 한쪽만 바꾸는 실수가 생긴다.
 */
@ConfigurationProperties(prefix = "ttak.admin-refresh-token")
public record AdminRefreshTokenProperties(Duration ttl) {

    public AdminRefreshTokenProperties {
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("ttak.admin-refresh-token.ttl은 0보다 커야 합니다");
        }
    }
}