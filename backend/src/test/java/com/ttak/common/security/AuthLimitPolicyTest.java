package com.ttak.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 운영 설정(application.yml)의 제한 값이 정책(S-02)과 같은지 확인한다.
 * 통합 테스트는 application-test.yml로 제한을 꺼 두어서, 운영 값을 잘못 바꿔도 다른 테스트가 잡지 못하기 때문이다.
 */
class AuthLimitPolicyTest {

    @EnableConfigurationProperties(AuthLimitProperties.class)
    static class TestConfig {
    }

    @Test
    @DisplayName("[S-02] application.yml의 제한 값은 5회, 15분, 1분 20회다")
    void productionValuesMatchPolicy() {
        new ApplicationContextRunner()
                // application.yml을 실제 앱처럼 읽게 한다 (프로필은 지정하지 않음 → test 설정이 섞이지 않음)
                .withInitializer(context -> ConfigDataEnvironmentPostProcessor.applyTo(context.getEnvironment()))
                .withUserConfiguration(TestConfig.class)
                .run(context -> {
                    AuthLimitProperties properties = context.getBean(AuthLimitProperties.class);
                    assertThat(properties.loginMaxFailures()).isEqualTo(5);
                    assertThat(properties.loginLockDuration()).isEqualTo(Duration.ofMinutes(15));
                    assertThat(properties.requestsPerMinute()).isEqualTo(20);
                });
    }
}