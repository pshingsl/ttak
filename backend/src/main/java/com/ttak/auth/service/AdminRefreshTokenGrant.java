package com.ttak.auth.service;

import java.time.Duration;

/**
 * 관리자 Refresh Token 발급·재발급 결과.
 *
 * @param adminId      토큰 주인 (재발급 때 새 Access Token을 만들 때 씀)
 * @param refreshToken 새 토큰 원문. 쿠키로 보낸 뒤에는 서버 어디에도 남지 않는다
 * @param maxAge       만료까지 남은 시간 = 쿠키 Max-Age. 재발급할수록 줄어든다 (로그인부터 8시간 고정이라)
 *
 * toString()을 바꾼 이유: 로그에 찍혀도 토큰 원문이 나가지 않게 (conventions.md 10장)
 */
public record AdminRefreshTokenGrant(long adminId, String refreshToken, Duration maxAge) {

    @Override
    public String toString() {
        return "AdminRefreshTokenGrant[adminId=" + adminId + ", refreshToken=***, maxAge=" + maxAge + "]";
    }
}