package com.ttak.common.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 로그인 시도 제한과 IP별 요청 수 제한 설정 (S-02, NFR-SEC-10). application.yml의 ttak.auth-limit.
 * 값이 잘못되면 서버가 켜지지 않는다 (JwtProperties와 같은 방식).
 * <p>
 * int 대신 Integer: 설정을 빠뜨리면 int는 조용히 0이 되어 "로그인 1번만 틀려도 잠김"이 된다.
 * Integer는 null이 되어 아래 검사에서 서버가 켜지지 않는다 (TtakPolicyProperties와 같은 이유).
 */
@ConfigurationProperties(prefix = "ttak.auth-limit")
public record AuthLimitProperties(Integer loginMaxFailures,
                                  Duration loginLockDuration,
                                  Integer requestsPerMinute,
                                  Integer maxTrackedKeys) {

    public AuthLimitProperties {
        requirePositive(loginMaxFailures, "login-max-failures");
        requirePositive(requestsPerMinute, "requests-per-minute");
        requirePositive(maxTrackedKeys, "max-tracked-keys");
        if (loginLockDuration == null || loginLockDuration.isZero() || loginLockDuration.isNegative()) {
            throw new IllegalArgumentException("ttak.auth-limit.login-lock-duration은 0보다 커야 합니다");
        }
    }

    private static void requirePositive(Integer value, String name) {
        if (value == null || value <= 0) {
            throw new IllegalArgumentException("ttak.auth-limit." + name + "은 1 이상이어야 합니다");
        }
    }
}
