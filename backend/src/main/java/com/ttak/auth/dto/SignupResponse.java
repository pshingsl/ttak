package com.ttak.auth.dto;

/**
 * 회원가입 응답 (api.md 4.1-1). 가입한 회원 ID만 돌려준다.
 * 로그인은 4.1 API로 따로 한다. 가입과 동시에 토큰을 주지 않는 이유: 가입과 로그인을 같은 경로로 처리해야
 * 로그인 시도 제한(S-02) 같은 규칙이 한 곳에만 있게 된다.
 */
public record SignupResponse(long memberId) {
}
