package com.ttak.auth.service;

import com.ttak.auth.dto.TokenResponse;

/**
 * 로그인·재발급 결과. 응답 본문(body)과, 쿠키로 보낼 Refresh Token 원문을 함께 담는다.
 * 컨트롤러가 body는 응답에, refreshToken은 Set-Cookie 헤더에 넣는다.
 */
public record IssuedTokens(TokenResponse body, String refreshToken) {

    @Override
    public String toString() {
        return "IssuedTokens[body=" + body + ", refreshToken=***]";
    }
}