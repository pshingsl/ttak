package com.ttak.order.client;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class TossPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfig.class);

    @EnableConfigurationProperties(TossProperties.class)
    static class TestConfig {
    }

    @Test
    @DisplayName("[16장] 시크릿 키가 없으면(환경변수를 안 넣음) 서버가 켜지지 않는다")
    void failsWithoutSecretKey() {
        runner.withPropertyValues(
                "ttak.toss.base-url=https://api.tosspayments.com",
                "ttak.toss.connect-timeout=3s",
                "ttak.toss.read-timeout=10s"
        ).run(context -> assertThat(context).hasFailed());
    }

    @Test
    @DisplayName("[POL-30] 제한 시간이 0이면 서버가 켜지지 않는다 (0 = 무한히 기다림이 될 수 있음)")
    void failsWithZeroTimeout() {
        runner.withPropertyValues(
                "ttak.toss.base-url=https://api.tosspayments.com",
                "ttak.toss.secret-key=test_sk_fake_for_ci_only",
                "ttak.toss.connect-timeout=3s",
                "ttak.toss.read-timeout=0s"
        ).run(context -> assertThat(context).hasFailed());
    }

    @Test
    @DisplayName("[10장] 설정 객체를 문자열로 찍어도 시크릿 키가 나오지 않는다")
    void toStringHidesSecretKey() {
        TossProperties properties = new TossProperties("https://api.tosspayments.com", "test_sk_fake_for_ci_only",
                Duration.ofSeconds(3), Duration.ofSeconds(10));

        assertThat(properties.toString()).doesNotContain("test_sk_fake_for_ci_only");
    }
}