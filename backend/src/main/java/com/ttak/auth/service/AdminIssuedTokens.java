package com.ttak.auth.service;

import com.ttak.auth.dto.AdminTokenResponse;

import java.time.Duration;

/**
 * 관리자 로그인·재발급 결과. 응답 본문(body)과 쿠키로 보낼 Refresh Token 원문·남은 시간을 함께 담는다.
 * 컨트롤러가 body는 응답에, refreshToken과 refreshTokenMaxAge는 Set-Cookie 헤더에 넣는다.
 */
public record AdminIssuedTokens(AdminTokenResponse body, String refreshToken, Duration refreshTokenMaxAge) {

    @Override
    public String toString() {
        return "AdminIssuedTokens[body=" + body + ", refreshToken=***, refreshTokenMaxAge=" + refreshTokenMaxAge + "]";
    }
}