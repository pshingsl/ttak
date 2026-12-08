package com.ttak.common.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.env.StandardEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 배포 서버(prod 프로필)와 로컬(local 프로필)이 실제로 받는 설정 값을 확인한다.
 *
 * [왜 필요한가]
 * 통합 테스트는 모두 test 프로필로 돈다. 그래서 application.yml에서 배포용 값을 빠뜨리거나 잘못 써도
 * 어떤 테스트도 실패하지 않는다. 실제로 #6에서 cookie-secure가 false로, forward-headers-strategy가 빠진 채로 머지됐다.
 * 배포 서버에서만 드러나는 보안 설정은 여기서 값으로 고정해 둔다.
 *
 * [어떻게 확인하나]
 * ConfigDataEnvironmentPostProcessor.applyTo: 실제 앱이 켜질 때처럼 application.yml과 프로필별 yml을 읽어
 * 빈 Environment에 채운다. 마지막 인자가 켤 프로필이다. 앱 전체를 띄우지 않아서 빠르다 (DB 없음).
 */
class DeployConfigPolicyTest {

    @Test
    @DisplayName("[NFR-SEC-02] 배포 프로필에서 Refresh Token 쿠키는 Secure다")
    void prodCookieIsSecure() {
        assertThat(load("prod").getProperty("ttak.refresh-token.cookie-secure")).isEqualTo("true");
    }

    @Test
    @DisplayName("[NFR-SEC-02] 로컬 프로필에서는 http라서 Secure를 끈다")
    void localCookieIsNotSecure() {
        assertThat(load("local").getProperty("ttak.refresh-token.cookie-secure")).isEqualTo("false");
    }

    @Test
    @DisplayName("[S-02, API 4.1] 배포 프로필에서 진짜 사용자 IP를 X-Forwarded-For로 판단한다 (Caddy 뒤)")
    void prodUsesForwardedHeaders() {
        assertThat(load("prod").getProperty("server.forward-headers-strategy")).isEqualTo("native");
    }

    /** 지정한 프로필로 설정 파일을 읽은 Environment */
    private StandardEnvironment load(String profile) {
        StandardEnvironment environment = new StandardEnvironment();
        // null, null: 파일 읽는 도구와 시작 컨텍스트는 기본값을 쓴다
        ConfigDataEnvironmentPostProcessor.applyTo(environment, null, null, profile);
        return environment;
    }
}
