package com.ttak.auth.dto;

/**
 * 로그인·재발급 응답 (api.md 4.1, 4.2).
 *
 * Refresh Token은 여기에 없다. 응답 본문이 아니라 HttpOnly 쿠키로만 보낸다 (api.md 1.2).
 * 본문에 있으면 프론트의 자바스크립트가 읽을 수 있고, 그러면 XSS 공격으로 훔쳐 갈 수 있다.
 * HttpOnly 쿠키는 자바스크립트가 읽을 수 없다.
 *
 * @param accessToken Access Token. 프론트는 메모리(Zustand)에만 두고, 요청마다 Authorization 헤더에 붙인다
 * @param expiresIn   Access Token 남은 시간(초). 1800 = 30분
 * @param member      로그인한 회원 요약
 */
public record TokenResponse(String accessToken, long expiresIn, MemberSummary member) {

    /**
     * 화면에 필요한 회원 정보만 담는다. Member를 그대로 쓰지 않는다 (conventions.md 9장, passwordHash 노출 방지).
     *
     * 판매자 여부는 넣지 않는다. 화면은 로그인 직후 GET /api/me로 받는다 (7-6).
     * 두 곳에서 주면 값이 어긋날 수 있고, 로그인(auth)이 판매자(seller) 테이블을 알게 된다.
     */
    public record MemberSummary(long memberId, String nickname) {
    }

    /** Access Token이 로그에 찍히지 않게. */
    @Override
    public String toString() {
        return "TokenResponse[accessToken=***, expiresIn=" + expiresIn + ", member=" + member + "]";
    }
}