package com.ttak.order.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Toss Payments 설정 (application.yml ttak.toss, POL-30).
 * 시크릿 키는 환경변수 TOSS_SECRET_KEY로만 받는다. 기본값 없음 → 없으면 서버가 켜지지 않는다 (conventions.md 16장).
 *
 * [toString을 직접 쓴 이유] record 기본 toString은 secretKey를 그대로 찍는다.
 * 설정 객체는 시작 로그나 오류 메시지에 통째로 찍히기 쉬워서 처음부터 가린다.
 */
@ConfigurationProperties(prefix = "ttak.toss")
public record TossProperties(String baseUrl, String secretKey, Duration connectTimeout, Duration readTimeout) {

    public TossProperties {
        if (baseUrl == null || !baseUrl.startsWith("http")) {
            throw new IllegalArgumentException("ttak.toss.base-url이 비어 있거나 http로 시작하지 않습니다");
        }
        if (secretKey == null || secretKey.isBlank()) {
            throw new IllegalArgumentException("ttak.toss.secret-key(환경변수 TOSS_SECRET_KEY)가 비어 있습니다");
        }
        requirePositive(connectTimeout, "connect-timeout");
        requirePositive(readTimeout, "read-timeout");
    }

    private static void requirePositive(Duration value, String name) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException("ttak.toss." + name + "는 0보다 커야 합니다");
        }
    }

    @Override
    public String toString() {
        return "TossProperties[baseUrl=" + baseUrl + ", secretKey=****, connectTimeout=" + connectTimeout
                + ", readTimeout=" + readTimeout + "]";
    }
}