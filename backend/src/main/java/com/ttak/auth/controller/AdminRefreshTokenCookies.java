package com.ttak.auth.controller;

import com.ttak.auth.service.RefreshTokenProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**Z
 * 관리자 Refresh Token 쿠키 (api.md 4.2-2, F-0 결정 C).
 *
 *   Set-Cookie: admin_refresh_token=...; Path=/api/auth/admin; Max-Age=28800; Secure; HttpOnly; SameSite=Lax
 *
 * 회원 쿠키(RefreshTokenCookies)와 다른 점
 *   이름  admin_refresh_token   회원 쿠키(refresh_token)와 한 브라우저에 같이 있어도 서로 덮어쓰지 않는다
 *   Path  /api/auth/admin       관리자 인증 API에만 실려 간다. 회원 재발급(/api/auth/refresh)에는 붙지 않는다
 *   Max-Age 만료까지 남은 시간   로그인부터 8시간 고정이라, 재발급할 때마다 줄어든 값을 넣는다 (DB 만료와 같은 때 지워지게)
 * HttpOnly·Secure·SameSite=Lax는 회원과 같고, Secure 여부도 같은 설정(ttak.refresh-token.cookie-secure)을 쓴다.
 *
 * 만들고 지우는 쿠키의 Path가 같아야 브라우저가 같은 쿠키로 보고 지운다. 그래서 둘 다 base()를 쓴다.
 */
@Component
@RequiredArgsConstructor
public class AdminRefreshTokenCookies {

    /** 쿠키 이름. 컨트롤러의 @CookieValue에서도 쓴다 */
    public static final String NAME = "admin_refresh_token";

    private static final String PATH = "/api/auth/admin";

    private final RefreshTokenProperties properties;

    /** 로그인·재발급 때 새 토큰을 심는 쿠키 */
    public ResponseCookie create(String rawRefreshToken, Duration maxAge) {
        return base(rawRefreshToken).maxAge(maxAge).build();
    }

    /** 로그아웃 때 쿠키를 지우는 쿠키 (Max-Age=0) */
    public ResponseCookie clear() {
        return base("").maxAge(0).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .sameSite("Lax")
                .path(PATH);
    }
}