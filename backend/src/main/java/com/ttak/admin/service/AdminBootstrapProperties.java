package com.ttak.admin.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 첫 관리자 계정 설정 (FR-AUTH-04, conventions.md 16장 "관리자 계정").
 *
 *   ttak:
 *     admin:
 *       login-id: ${ADMIN_LOGIN_ID:}   ← 비밀값이지만 빈 기본값을 둔다 (아래 2번)
 *       password: ${ADMIN_PASSWORD:}
 *       name: 관리자
 *
 * 규칙 (conventions.md 16장)
 *   1. 둘 다 비어 있으면 만들지 않고 넘어간다 → .env가 없는 GitHub Actions, 테스트
 *   2. 하나만 비어 있으면 서버가 켜지지 않는다 → 아이디만 넣고 비밀번호를 빠뜨린 설정 실수
 *   3. 비밀번호가 12자보다 짧으면 서버가 켜지지 않는다
 *
 * 오류 메시지에 아이디·비밀번호 값을 넣지 않는다 (서버 시작 로그에 찍힘).
 */
@ConfigurationProperties(prefix = "ttak.admin")
public record AdminBootstrapProperties(String loginId, String password, String name) {

    private static final int MIN_PASSWORD_LENGTH = 12;

    public AdminBootstrapProperties {
        boolean hasLoginId = loginId != null && !loginId.isBlank();
        boolean hasPassword = password != null && !password.isBlank();

        if (hasLoginId != hasPassword) {
            throw new IllegalArgumentException("ADMIN_LOGIN_ID와 ADMIN_PASSWORD는 둘 다 넣거나 둘 다 비워야 합니다");
        }
        if (hasPassword && password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("ADMIN_PASSWORD는 " + MIN_PASSWORD_LENGTH + "자 이상이어야 합니다");
        }
        if (name == null || name.isBlank()) {
            name = "관리자";
        }
    }

    /** 관리자 계정을 만들도록 설정됐는지 */
    public boolean isConfigured() {
        return loginId != null && !loginId.isBlank();
    }

    /** 비밀번호가 로그에 찍히지 않게 */
    @Override
    public String toString() {
        return "AdminBootstrapProperties[configured=" + isConfigured() + ", name=" + name + "]";
    }
}