package com.ttak.payout.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 모의 은행 호출 설정 (application.yml ttak.bank, POL-30).
 * 주소는 환경변수 MOCK_BANK_URL로만 받는다. 기본값 없음 → 없으면 서버가 켜지지 않는다 (conventions.md 16장).
 *
 * @param staleRequestAfter "요청함(REQUESTED)" 시도를 "앱이 호출 중에 멈춘 시도"로 보고 결과를 조회하기까지 기다리는 시간 (12-0 약점 ①).
 *                          응답 제한 시간보다 짧으면, 아직 응답을 기다리는 시도를 조회해서 "기록 없음 = 실패"로 오판한다.
 *                          그래서 readTimeout보다 길어야 서버가 켜진다
 */
@ConfigurationProperties(prefix = "ttak.bank")
public record BankProperties(String baseUrl, Duration connectTimeout, Duration readTimeout, Duration staleRequestAfter) {

    public BankProperties {
        if (baseUrl == null || !baseUrl.startsWith("http")) {
            throw new IllegalArgumentException("ttak.bank.base-url(환경변수 MOCK_BANK_URL)이 비어 있거나 http로 시작하지 않습니다");
        }
        requirePositive(connectTimeout, "connect-timeout");
        requirePositive(readTimeout, "read-timeout");
        requirePositive(staleRequestAfter, "stale-request-after");
        if (staleRequestAfter.compareTo(readTimeout.plus(connectTimeout)) <= 0) {
            throw new IllegalArgumentException("ttak.bank.stale-request-after는 connect-timeout + read-timeout보다 길어야 합니다");
        }
    }

    private static void requirePositive(Duration value, String name) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException("ttak.bank." + name + "는 0보다 커야 합니다");
        }
    }
}