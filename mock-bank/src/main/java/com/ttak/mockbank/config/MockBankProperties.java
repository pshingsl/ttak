package com.ttak.mockbank.config;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * 모의 은행 설정 (prefix mock-bank).
 *
 * @param noResponseDelay 끝자리 888일 때 응답을 늦추는 시간. 정산 서버의 은행 응답 제한 시간(10초, POL-30)보다 길어야
 *                        "응답 없음"이 재현된다. 테스트는 짧게 줄인다
 */
@Validated
@ConfigurationProperties(prefix = "mock-bank")
public record MockBankProperties(@NotNull Duration noResponseDelay) {
}