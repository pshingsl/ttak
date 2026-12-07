package com.ttak.auth.controller;

import com.ttak.auth.service.RefreshTokenProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Refresh Token 쿠키를 만든다 (api.md 4.1, NFR-SEC-02).
 *
 *   Set-Cookie: refresh_token=...; Path=/api/auth; Max-Age=1209600; Secure; HttpOnly; SameSite=Lax
 *
 * [각 속성이 막는 것]
 *   HttpOnly       자바스크립트(document.cookie)로 읽을 수 없다 → XSS로 훔쳐 갈 수 없다
 *   Secure         HTTPS로만 보낸다 → 공용 와이파이에서 엿볼 수 없다 (로컬은 http라 설정으로 끔)
 *   SameSite=Lax   다른 사이트에서 보낸 POST 요청에는 붙지 않는다 → 다른 사이트가 우리 재발급 API를 몰래 부를 수 없다 (CSRF)
 *   Path=/api/auth 인증 API에만 붙는다 → 상품 조회 같은 다른 요청에는 아예 실려 가지 않아, 새어 나갈 기회가 줄어든다
 *   Max-Age        14일 뒤 브라우저가 스스로 지운다 (DB의 만료와 같게)
 *
 * 만들고 지우는 쿠키의 속성(Path 등)이 같아야 한다. 다르면 브라우저가 "다른 쿠키"로 보고 지우지 않는다.
 * 그래서 두 메서드가 같은 base()를 쓴다.
 */
@Component
@RequiredArgsConstructor
public class RefreshTokenCookies {

    /** 쿠키 이름. 컨트롤러의 @CookieValue에서도 쓴다. */
    public static final String NAME = "refresh_token";

    private static final String PATH = "/api/auth";

    private final RefreshTokenProperties properties;

    /** 로그인·재발급 때 새 토큰을 심는 쿠키 */
    public ResponseCookie create(String rawRefreshToken) {
        return base(rawRefreshToken).maxAge(properties.ttl()).build();
    }

    /** 로그아웃 때 쿠키를 지우는 쿠키. Max-Age=0이면 브라우저가 바로 지운다. */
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