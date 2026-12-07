package com.ttak.auth.service;

/**
 * 재발급 결과. 누구의 토큰인지(→ 새 Access Token을 만들 때 씀)와 새 Refresh Token 원문.
 * 6-5의 재발급 API가 이걸 받아 Access Token을 만들고, 새 원문을 쿠키로 보낸다.
 *
 * toString()을 바꾼 이유는 SignupRequest와 같다. 로그에 찍혀도 토큰 원문이 나가지 않게.
 */
public record RotatedRefreshToken(long memberId, String refreshToken) {

    @Override
    public String toString() {
        return "RotatedRefreshToken[memberId=" + memberId + ", refreshToken=***]";
    }
}